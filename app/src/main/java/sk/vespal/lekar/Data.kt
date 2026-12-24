package sk.vespal.lekar

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime

/** Zoznamy, ktoré GitHub pravidelne obnovuje: miesta raz týždenne, pohotovosti lekární každý deň. */
private const val BASE = "https://raw.githubusercontent.com/sevcikjaroslav1-commits/LekarPlus/main/app/src/main/assets/"
private const val PLACES = "miesta.json"
private const val DUTY = "pohotovosti.json"

val KRAJE = linkedMapOf(
    "BA" to "Bratislavský kraj", "TT" to "Trnavský kraj", "TN" to "Trenčiansky kraj", "NR" to "Nitriansky kraj",
    "ZA" to "Žilinský kraj", "BB" to "Banskobystrický kraj", "PO" to "Prešovský kraj", "KE" to "Košický kraj"
)

enum class Kind { PHARMACY, HOSPITAL }

/** Lekárenská pohotovostná služba v jeden deň, časy v minútach od polnoci (koniec môže byť po polnoci, napr. 1560). */
class Duty(val date: LocalDate, val from: Int, val to: Int) {
    fun covers(t: LocalDateTime): Boolean {
        val m = t.hour * 60 + t.minute
        val d = t.toLocalDate()
        return (d == date && m in from until to) || (d == date.plusDays(1) && to > 1440 && m < to - 1440)
    }
    fun endsAt(): Int = to % 1440
}

class Place(
    val id: String, private val rawName: String, val pos: Pos, val city: String, val street: String,
    val kraj: String, val phone: String, val web: String, val hours: Hours?, val hoursRaw: String,
    val kind: Kind, val emergency: Boolean, val unsure: Boolean
) {
    val isPharmacy get() = kind == Kind.PHARMACY
    val name: String
        get() = rawName.ifEmpty { (if (isPharmacy) tr("Lekáreň", "Pharmacy") else tr("Nemocnica", "Hospital")) + if (city.isNotEmpty()) " $city" else "" }
    val address: String
        get() = listOf(street, city).filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { KRAJE[kraj] ?: "" }
    val shortName: String get() = name
    val cityFirst: String
        get() = listOf(city, street).filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { KRAJE[kraj] ?: "" }
    val search: String by lazy { fold("$rawName $city $street " + if (isPharmacy) "lekaren" else "nemocnica") }

    /** Rozpis pohotovostí z e-VÚC (len lekárne). */
    val duties: List<Duty> get() = App.duties[id].orEmpty()
    fun dutyNow(t: LocalDateTime): Duty? = duties.firstOrNull { it.covers(t) }
    /** Dnešná služba, ktorá ešte neskončila. */
    fun dutyToday(t: LocalDateTime): Duty? = dutyNow(t) ?: duties.firstOrNull { it.date == t.toLocalDate() && t.hour * 60 + t.minute < it.from }
    /** Otvorené teraz: služba, nonstop alebo bežné hodiny. */
    fun openNow(t: LocalDateTime): Boolean = dutyNow(t) != null || hours?.at(t)?.state == Open.YES
}

class Town(val name: String, val pos: Pos)

/** Celý stav aplikácie. Všetko sa ukladá iba v telefóne. */
object App {
    var places by mutableStateOf<List<Place>>(emptyList())
        private set
    /** Lekárne z rozpisu e-VÚC, ktoré v zozname z mapy chýbajú (poloha podľa adresy). */
    private var base: List<Place> = emptyList()
    private var extra: List<Place> = emptyList()
    var towns by mutableStateOf<List<Town>>(emptyList())
        private set
    var duties by mutableStateOf<Map<String, List<Duty>>>(emptyMap())
        private set
    var updated by mutableStateOf("")
        private set
    var dutyUpdated by mutableStateOf("")
        private set

    var contact = CONTACT_EMAIL
        private set

    var started by mutableStateOf(false)
        private set
    /** Stred hľadania: poloha z GPS alebo zvolené mesto. null = celé Slovensko. */
    var center by mutableStateOf<Pos?>(null)
    var centerName by mutableStateOf("")
    var fromGps by mutableStateOf(false)
    var locating by mutableStateOf(false)
    /** 20, 50, 100 alebo 0 = celé Slovensko. */
    var radius by mutableStateOf(20)
    /** Lekárne alebo nemocnice: prepínač hore na mape aj v zozname. */
    var kind by mutableStateOf(Kind.PHARMACY)
    var onlyOpen by mutableStateOf(false)
    var onlyDuty by mutableStateOf(false)
    var onlyNonstop by mutableStateOf(false)
    var onlyEr by mutableStateOf(false)
    var detail by mutableStateOf<Place?>(null)

    val favs = mutableStateListOf<String>()

    private var loaded = false
    private fun sp(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun init(ctx: Context) {
        if (loaded) return
        loaded = true
        val sp = sp(ctx)
        started = sp.getBoolean("started", false)
        radius = sp.getInt("radius", 20)
        kind = if (sp.getString("kind", "l") == "h") Kind.HOSPITAL else Kind.PHARMACY
        favs += sp.getString("favs", "")!!.split(',').filter { it.isNotEmpty() }
    }

    suspend fun load(ctx: Context) {
        if (places.isEmpty()) {
            withContext(Dispatchers.IO) { newest(ctx, PLACES)?.let { runCatching { parsePlaces(it) }.getOrNull() } }?.let { show(it) }
            withContext(Dispatchers.IO) { newest(ctx, DUTY)?.let { runCatching { parseDuty(it) }.getOrNull() } }?.let { showDuty(it) }
        }
        refresh(ctx)
    }

    /** Novší z dvoch: zoznam v apke alebo naposledy stiahnutý. */
    private fun newest(ctx: Context, name: String): String? {
        val own = runCatching { ctx.assets.open(name).bufferedReader().use { it.readText() } }.getOrNull()
        val net = runCatching { File(ctx.filesDir, name).takeIf { it.exists() }?.readText() }.getOrNull()
        val u = { s: String? -> s?.let { runCatching { JSONObject(it).optString("updated") }.getOrNull() } ?: "" }
        return if (net != null && u(net) >= u(own)) net else own
    }

    /** Miesta raz denne, pohotovosti každé 3 hodiny; bez internetu ostáva uložené. */
    private suspend fun refresh(ctx: Context) {
        val sp = sp(ctx)
        val now = System.currentTimeMillis()
        if (now - sp.getLong("checkedDuty", 0) > 3 * 3600_000L) {
            download(DUTY, ctx) { t -> parseDuty(t).takeIf { it.updated >= dutyUpdated } }?.let {
                sp.edit().putLong("checkedDuty", now).apply()
                showDuty(it)
            }
        }
        if (now - sp.getLong("checked", 0) > 24 * 3600_000L) {
            download(PLACES, ctx) { t -> parsePlaces(t).takeIf { it.places.size >= 300 && it.places.size >= places.size * 0.6 } }?.let { fresh ->
                sp.edit().putLong("checked", now).apply()
                if (fresh.updated > updated) show(fresh)
            }
        }
    }

    private suspend fun <T> download(name: String, ctx: Context, check: (String) -> T?): T? = withContext(Dispatchers.IO) {
        runCatching {
            val c = URL(BASE + name).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000
            c.readTimeout = 25_000
            try {
                if (c.responseCode != 200) return@runCatching null
                val text = c.inputStream.bufferedReader().use { it.readText() }
                check(text)?.also {
                    val tmp = File(ctx.filesDir, "$name.tmp")
                    tmp.writeText(text)
                    tmp.renameTo(File(ctx.filesDir, name))
                }
            } finally {
                c.disconnect()
            }
        }.getOrNull()
    }

    private class Parsed(val contact: String, val updated: String, val towns: List<Town>, val places: List<Place>)

    private fun show(d: Parsed) {
        updated = d.updated
        if ('@' in d.contact) contact = d.contact
        towns = d.towns
        base = d.places
        merge()
    }

    private fun showDuty(d: DutyData) {
        dutyUpdated = d.updated
        extra = d.places
        duties = d.duties
        merge()
    }

    private fun merge() {
        val known = base.mapTo(HashSet()) { it.id }
        places = base + extra.filter { it.id !in known }
    }

    private fun parsePlaces(text: String): Parsed {
        val o = JSONObject(text)
        val items = o.getJSONArray("items")
        val t = o.optJSONArray("towns") ?: JSONArray()
        return Parsed(
            o.optString("contact"),
            o.optString("updated"),
            (0 until t.length()).map { i -> t.getJSONArray(i).let { Town(it.getString(0), Pos(it.getDouble(1), it.getDouble(2))) } },
            readPlaces(items)
        )
    }

    private fun readPlaces(items: JSONArray): List<Place> = (0 until items.length()).map { i ->
        items.getJSONObject(i).let {
            val h = it.optString("h")
            Place(it.getString("id"), it.optString("n"), Pos(it.getDouble("la"), it.getDouble("lo")), it.optString("c"),
                it.optString("a"), it.optString("k"), it.optString("p"), it.optString("w"),
                runCatching { Hours.parse(h) }.getOrNull(), h,
                if (it.optString("t") == "h") Kind.HOSPITAL else Kind.PHARMACY, it.optInt("e") == 1, it.optInt("u") == 1)
        }
    }

    private class DutyData(val updated: String, val places: List<Place>, val duties: Map<String, List<Duty>>)

    /** {"updated": "...", "places": [...], "items": [{"id": "n123", "d": "2026-12-24", "f": 720, "t": 1200}, ...]} */
    private fun parseDuty(text: String): DutyData {
        val o = JSONObject(text)
        val a = o.getJSONArray("items")
        val m = HashMap<String, MutableList<Duty>>()
        for (i in 0 until a.length()) {
            val x = a.getJSONObject(i)
            val id = x.optString("id")
            if (id.isEmpty()) continue
            runCatching { Duty(LocalDate.parse(x.getString("d")), x.getInt("f"), x.getInt("t")) }.getOrNull()?.let { m.getOrPut(id) { mutableListOf() } += it }
        }
        m.values.forEach { l -> l.sortWith(compareBy({ it.date }, { it.from })) }
        return DutyData(o.optString("updated"), runCatching { readPlaces(o.optJSONArray("places") ?: JSONArray()) }.getOrDefault(emptyList()), m)
    }

    fun start(ctx: Context) {
        started = true
        sp(ctx).edit().putBoolean("started", true).apply()
    }

    fun pickRadius(ctx: Context, r: Int) {
        radius = r
        sp(ctx).edit().putInt("radius", r).apply()
    }

    fun pickKind(ctx: Context, k: Kind) {
        kind = k
        sp(ctx).edit().putString("kind", if (k == Kind.HOSPITAL) "h" else "l").apply()
    }

    fun moveTo(p: Pos, gps: Boolean, name: String? = null) {
        center = p
        fromGps = gps
        centerName = name ?: towns.minByOrNull { distKm(p, it.pos) }?.takeIf { distKm(p, it.pos) < 40 }?.name ?: ""
        if (radius == 0) radius = 20
    }

    fun wholeCountry() {
        center = null
        fromGps = false
    }

    fun dist(v: Place): Double? = center?.let { distKm(it, v.pos) }

    /** Miesta na mape podľa druhu, okruhu a filtrov. Lekárne so službou idú prvé, potom najbližšie. */
    fun visible(now: LocalDateTime): List<Place> {
        val l = places.filter { v ->
            val d = dist(v)
            v.kind == kind && (d == null || radius == 0 || d <= radius) &&
                if (kind == Kind.PHARMACY) {
                    (!onlyOpen || v.openNow(now)) && (!onlyDuty || v.dutyToday(now) != null) && (!onlyNonstop || v.hours?.nonstop == true)
                } else (!onlyEr || v.emergency)
        }
        return sorted(l).sortedBy { if (it.isPharmacy) rank(it, now) else if (it.emergency) 0 else 1 }
    }

    /** 0 = má službu teraz, 1 = služba neskôr dnes, 2 = otvorené, 3 = ostatné. */
    fun rank(v: Place, now: LocalDateTime): Int = if (!v.isPharmacy) 0 else when {
        v.dutyNow(now) != null || v.hours?.nonstop == true -> 0
        v.dutyToday(now) != null -> 1
        v.openNow(now) -> 2
        else -> 3
    }

    fun sorted(l: List<Place>): List<Place> {
        val c = center
        return if (c != null) l.sortedBy { distKm(c, it.pos) } else l.sortedBy { fold(it.city + " " + it.name) }
    }

    fun toggleFav(ctx: Context, id: String) {
        if (!favs.remove(id)) favs.add(id)
        sp(ctx).edit().putString("favs", favs.joinToString(",")).apply()
    }
}
