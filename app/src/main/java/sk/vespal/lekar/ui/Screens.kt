package sk.vespal.lekar.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sk.vespal.lekar.App
import sk.vespal.lekar.Device
import sk.vespal.lekar.Hours
import sk.vespal.lekar.KRAJE
import sk.vespal.lekar.Kind
import sk.vespal.lekar.Lang
import sk.vespal.lekar.Place
import sk.vespal.lekar.fold
import sk.vespal.lekar.tr
import java.time.LocalDate
import java.time.LocalDateTime

private val LIST_PADDING = PaddingValues(12.dp, 2.dp, 12.dp, 12.dp)

/** Všetky lekárne alebo nemocnice na Slovensku, hľadanie aj bez GPS. */
@Composable
fun AllScreen() {
    val now by rememberNow()
    var q by rememberSaveable { mutableStateOf("") }
    var kraj by rememberSaveable { mutableStateOf("") }
    var abc by rememberSaveable { mutableStateOf(false) }
    val kind = App.kind
    val nearest = App.center != null && !abc
    val list = remember(App.places, App.duties, kind, App.center, q, kraj, nearest, now.toLocalDate()) {
        val words = fold(q).split(' ').filter { it.isNotEmpty() }
        val found = App.places.filter { v -> v.kind == kind && (kraj.isEmpty() || v.kraj == kraj) && words.all { it in v.search } }
        if (nearest) App.sorted(found).sortedBy { App.rank(it, now).coerceAtMost(2) } else found.sortedBy { fold(it.city + " " + it.name) }
    }
    val state = rememberLazyListState()
    LaunchedEffect(q, kraj, nearest, kind) { state.scrollToItem(0) }
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.background(C.Surface).statusBarsPadding().padding(start = 12.dp, end = 12.dp, top = 5.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Logo(34.dp)
                Title(if (kind == Kind.PHARMACY) tr("Všetky lekárne", "All pharmacies") else tr("Všetky nemocnice", "All hospitals"))
                Text(
                    count(App.places.count { it.kind == kind }, kind), color = C.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.weight(1f)
                )
            }
            KindSwitch()
            SearchField(q, if (kind == Kind.PHARMACY) tr("Hľadať mesto alebo lekáreň", "Search town or pharmacy") else tr("Hľadať mesto alebo nemocnicu", "Search town or hospital")) { q = it }
            Segments(listOf("" to tr("Všetky", "All")) + KRAJE.keys.map { it to it }, kraj, firstWeight = 1.75f, size = 13, accent = kindColor(kind), height = 34.dp) { kraj = it }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                when {
                    kraj.isNotEmpty() -> KRAJE[kraj] + " · " + count(list.size, kind)
                    q.isNotBlank() -> count(list.size, kind)
                    nearest && kind == Kind.PHARMACY -> tr("Pohotovosť a otvorené prvé, potom najbližšie", "On duty and open first, then nearest")
                    nearest -> tr("Zoradené od najbližšej", "Nearest first")
                    else -> tr("Zoradené podľa miest", "Sorted by town")
                },
                color = C.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
            if (App.center != null) {
                BigButton(
                    if (abc) tr("Od najbližšej", "Nearest first") else tr("Podľa miest", "By town"), Color(0xFFE3EAF3),
                    height = 36.dp, size = 13, textColor = C.Text
                ) { abc = !abc }
            }
        }
        LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = LIST_PADDING, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (list.isEmpty() && App.places.isNotEmpty()) item {
                Text(tr("Nič sa nenašlo.", "Nothing found."), color = C.Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp))
            }
            items(list, key = { it.id }) { PlaceCard(it, now) }
        }
    }
}

@Composable
private fun SearchField(value: String, hint: String, onChange: (String) -> Unit) {
    val shape = RoundedCornerShape(11.dp)
    BasicTextField(
        value, onChange, Modifier.fillMaxWidth().semantics { contentDescription = hint }, singleLine = true,
        textStyle = TextStyle(color = C.Text, fontSize = 16.sp), cursorBrush = SolidColor(C.Teal),
        decorationBox = { field ->
            Row(
                Modifier.fillMaxWidth().height(44.dp).background(C.Field, shape).border(1.dp, C.Line, shape).padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, null, tint = C.Muted, modifier = Modifier.size(21.dp))
                Box(Modifier.weight(1f).padding(horizontal = 9.dp)) {
                    if (value.isEmpty()) Text(hint, color = C.Muted, fontSize = 16.sp, maxLines = 1)
                    field()
                }
                if (value.isNotEmpty()) Box(
                    Modifier.size(44.dp).clickable(role = Role.Button) { onChange("") }, contentAlignment = Alignment.Center
                ) { Icon(Icons.Rounded.Close, tr("Vymazať", "Clear"), tint = C.Muted, modifier = Modifier.size(20.dp)) }
            }
        }
    )
}

private val DAYS_SK = listOf("pondelok", "utorok", "streda", "štvrtok", "piatok", "sobota", "nedeľa")
private val DAYS_EN = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
private fun dayName(d: LocalDate) = (if (Lang.isEn) DAYS_EN else DAYS_SK)[d.dayOfWeek.value - 1]

/** Pohotovosť: lekáreň so službou, nemocnica s urgentným príjmom, 155 a 112. */
@Composable
fun EmergencyScreen() {
    val ctx = LocalContext.current
    val now by rememberNow()
    val pharm = remember(App.places, App.center) { App.sorted(App.places.filter { it.isPharmacy }) }
    val dutyNow = remember(pharm, App.duties, now) { pharm.filter { it.dutyNow(now) != null || it.hours?.nonstop == true } }
    val later = remember(pharm, App.duties, now) { pharm.filter { it.dutyNow(now) == null && it.dutyToday(now) != null } }
    val openNow = remember(pharm, App.duties, now) { pharm.filter { it !in dutyNow && it.openNow(now) } }
    // nemocnice s urgentným príjmom; ak ho pri najbližších nepoznáme, aspoň najbližšie nemocnice
    val er = remember(App.places, App.center) {
        val h = App.sorted(App.places.filter { !it.isPharmacy })
        val e = h.filter { it.emergency }
        if (App.center != null && (e.isEmpty() || App.dist(e[0])!! > 40)) h.take(3) else e
    }
    val ask = rememberLocationRequest(onDenied = { Device.locationDenied(ctx) })
    val known = App.center != null
    val top = if (known) dutyNow.firstOrNull() ?: openNow.firstOrNull() ?: later.firstOrNull() else null
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().background(C.Indigo).statusBarsPadding().padding(start = 12.dp, end = 12.dp, top = 3.dp, bottom = 10.dp)) {
            Text(tr("Pohotovosť teraz", "On duty now"), color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text(
                dayName(now.toLocalDate()).replaceFirstChar { it.uppercase() } + " ${now.dayOfMonth}. ${now.monthValue}. · " + Hours.hm(now.hour * 60 + now.minute) +
                    (if (known && App.centerName.isNotEmpty()) " · " + App.centerName else ""),
                color = Color(0xFFE0E3FF), fontSize = 13.sp, fontWeight = FontWeight.Medium
            )
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp, 10.dp, 12.dp, 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!known) item {
                BigButton(tr("Nájsť najbližšie podľa polohy", "Find the nearest by location"), C.Indigo, Modifier.fillMaxWidth(), Icons.Rounded.NearMe, 50.dp, 16) { ask() }
            }
            if (top != null) item { Nearest(top, now) }
            val restNow = (dutyNow - top).filterNotNull().take(3)
            if (restNow.isNotEmpty()) item { Section(tr("Ďalšie lekárne s pohotovosťou", "More pharmacies on duty")) }
            items(restNow, key = { "n" + it.id }) { PlaceCard(it, now) }
            val restLater = (later - top).filterNotNull().take(3)
            if (restLater.isNotEmpty()) item { Section(tr("Dnes ešte slúžia", "On duty later today")) }
            items(restLater, key = { "l" + it.id }) { PlaceCard(it, now) }
            if (er.isNotEmpty()) item {
                Section(if (er.all { it.emergency }) tr("Nemocnice s urgentným príjmom", "Hospitals with an emergency department") else tr("Najbližšie nemocnice", "Nearest hospitals"))
            }
            items(er.take(if (known) 2 else 5), key = { "h" + it.id }) { PlaceCard(it, now) }
            val restOpen = (openNow - top).filterNotNull().take(if (known) 5 else 0)
            if (restOpen.isNotEmpty()) item { Section(tr("Ďalšie otvorené lekárne", "Other open pharmacies")) }
            items(restOpen, key = { "o" + it.id }) { PlaceCard(it, now) }
            item { Rescue() }
            item {
                Text(
                    (if (App.duties.isEmpty()) tr("Rozpis pohotovostí lekární sa zatiaľ nepodarilo načítať. ", "The pharmacy duty schedule could not be loaded yet. ")
                    else tr("Pohotovosti lekární podľa rozpisov samosprávnych krajov (e-VÚC). ", "Pharmacy duty hours from regional schedules (e-VÚC). ")) +
                        tr("Rozpis sa môže zmeniť, pred cestou radšej zavolaj.", "Schedules may change, please call before you go."),
                    color = C.Muted, fontSize = 13.sp, modifier = Modifier.padding(4.dp)
                )
            }
        }
    }
}

private operator fun List<Place>.minus(p: Place?): List<Place?> = if (p == null) this else filter { it.id != p.id }

@Composable
private fun Nearest(v: Place, now: LocalDateTime) {
    val ctx = LocalContext.current
    val shape = RoundedCornerShape(14.dp)
    val duty = v.dutyNow(now) != null || v.hours?.nonstop == true
    Column(
        Modifier.fillMaxWidth().clip(shape).background(C.Surface).border(2.dp, C.Indigo, shape).clickable { App.detail = v }.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PlaceIcon(Kind.PHARMACY, true, 44.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    when {
                        duty -> tr("Najbližšia lekáreň s pohotovosťou", "Nearest pharmacy on duty")
                        v.openNow(now) -> tr("Najbližšia otvorená lekáreň", "Nearest open pharmacy")
                        else -> tr("Najbližšia pohotovosť dnes", "Nearest duty today")
                    },
                    color = C.Indigo, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                )
                Text(v.name, color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                StatusLine(v, now)
                Text(v.cityFirst, color = C.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            App.dist(v)?.let { Text(km(it), color = C.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (v.phone.isNotEmpty()) BigButton(tr("Zavolať", "Call"), C.Green, Modifier.weight(1.5f), Icons.Rounded.Call, 48.dp, 16) { Device.call(ctx, v) }
            BigButton(tr("Trasa", "Route"), C.Blue, Modifier.weight(1f), Icons.Rounded.NearMe, 48.dp, 16) { Device.navigate(ctx, v) }
        }
    }
}

/** Záchranka: 155 a 112. */
@Composable
private fun Rescue() {
    val ctx = LocalContext.current
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp).background(Color(0xFFFDECEA), RoundedCornerShape(13.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(tr("Ohrozenie života?", "Life in danger?"), color = Color(0xFF7A1C17), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(tr("Volaj záchranku.", "Call an ambulance."), color = Color(0xFF7A1C17), fontSize = 13.sp)
        }
        BigButton("155", C.Red, icon = Icons.Rounded.Call, height = 46.dp, size = 17) { Device.dial(ctx, "155") }
        BigButton("112", Color.White, Modifier.border(1.5.dp, C.Red, RoundedCornerShape(10.dp)), height = 46.dp, size = 17, textColor = C.Red) { Device.dial(ctx, "112") }
    }
}

@Composable
private fun Section(t: String) =
    Text(t, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 2.dp, top = 4.dp))

@Composable
fun DetailScreen(v: Place) {
    val ctx = LocalContext.current
    val now by rememberNow()
    BackHandler { App.detail = null }
    val color = kindColor(v.kind)
    Column(
        Modifier
            .fillMaxSize()
            .background(C.Bg)
            .pointerInput(Unit) {} // dotyky neprejdú na mapu pod detailom
            .verticalScroll(rememberScrollState())
    ) {
        Column(
            Modifier.fillMaxWidth().background(color).statusBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            BigButton(tr("Späť", "Back"), Color(0x33000000), icon = Icons.AutoMirrored.Rounded.ArrowBack) { App.detail = null }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(50.dp).background(Color.White, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.Canvas(Modifier.size(32.dp)) { if (v.isPharmacy) drawCross(color) else drawH(color, size.minDimension * 1.15f) }
                }
                Text(v.name, color = Color.White, fontSize = 23.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            }
            Text(listOfNotNull(v.address, KRAJE[v.kraj]).distinct().joinToString(" · "), color = Color.White, fontSize = 15.sp)
            StatusPills(v, now)
        }
        Column(Modifier.padding(15.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Actions(v, 54.dp, 17)
            if (v.isPharmacy && v.duties.any { !it.date.isBefore(now.toLocalDate()) }) Card {
                Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Icon(Icons.Rounded.NightsStay, null, tint = C.Indigo, modifier = Modifier.size(20.dp))
                        Heading(tr("Pohotovosť", "Duty hours"))
                    }
                    v.duties.filter { !it.date.isBefore(now.toLocalDate()) }.take(7).forEach { d ->
                        val today = d.date == now.toLocalDate()
                        Line(
                            if (today) tr("Dnes", "Today") else dayName(d.date).replaceFirstChar { it.uppercase() } + " ${d.date.dayOfMonth}. ${d.date.monthValue}.",
                            Hours.hm(d.from) + " – " + Hours.hm(d.endsAt()), if (today) C.Indigo else C.Text, bold = today
                        )
                    }
                }
            }
            Card {
                SelectionContainer {
                    Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Heading(tr("Kontakt", "Contact"))
                        val none = tr("neuvedené", "not listed")
                        Line(tr("Telefón", "Phone"), v.phone.ifEmpty { none })
                        Line(tr("Adresa", "Address"), v.address)
                        if (v.web.isEmpty()) Line("Web", none)
                        else Line("Web", v.web.removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/'), C.Blue) { Device.web(ctx, v.web) }
                    }
                }
            }
            Card {
                Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Heading(tr("Otváracie hodiny", "Opening hours"))
                    val h = v.hours
                    when {
                        h == null && v.hoursRaw.isNotEmpty() -> Text(v.hoursRaw, color = C.Text, fontSize = 15.sp)
                        h == null && !v.isPharmacy && v.emergency -> Text(tr("Urgentný príjem nonstop, 24 hodín denne", "Emergency department open 24 hours"), color = C.Text, fontSize = 15.sp)
                        h == null -> Text(tr("Hodiny nepoznáme, over si ich telefonicky.", "Hours are unknown, please call to check."), color = C.Muted, fontSize = 15.sp)
                        h.nonstop -> Text(tr("Nonstop, 24 hodín denne", "Open 24 hours"), color = C.Text, fontSize = 15.sp)
                        else -> {
                            val names = if (Lang.isEn) DAYS_EN else DAYS_SK.map { it.replaceFirstChar { c -> c.uppercase() } }
                            names.forEachIndexed { i, n ->
                                val r = h.ranges(i)
                                Line(
                                    n, if (r.isEmpty()) tr("zatvorené", "closed") else r.joinToString(", ") { Hours.hm(it.first) + " – " + Hours.hm(it.last) },
                                    bold = now.dayOfWeek.value - 1 == i
                                )
                            }
                        }
                    }
                }
            }
            val fav = v.id in App.favs
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton(
                    if (fav) tr("Uložené", "Saved") else tr("Uložiť", "Save"), if (fav) color else C.Surface,
                    Modifier.weight(1f).border(1.dp, color, RoundedCornerShape(10.dp)), height = 48.dp, textColor = if (fav) Color.White else color
                ) { App.toggleFav(ctx, v.id) }
                BigButton(
                    tr("Nahlásiť chybu", "Report error"), C.Surface,
                    Modifier.weight(1f).border(1.dp, C.Line, RoundedCornerShape(10.dp)), height = 48.dp, textColor = C.Text
                ) { Device.report(ctx, v) }
            }
            Text(
                tr("Údaje: prispievatelia OpenStreetMap a Overture Maps, pohotovosti e-VÚC. Pred cestou si ich over telefonicky.",
                    "Data: OpenStreetMap contributors and Overture Maps, duty hours e-VÚC. Please call before you go."),
                color = C.Muted, fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun Heading(t: String) = Text(t, color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)

@Composable
private fun Line(a: String, b: String, color: Color = C.Text, bold: Boolean = false, onClick: (() -> Unit)? = null) {
    val w = if (bold) FontWeight.Bold else FontWeight.Normal
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(a, color = if (bold) color else C.Muted, fontSize = 15.sp, fontWeight = w)
        Text(b, color = color, fontSize = 15.sp, fontWeight = w, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

/** Obľúbené miesta a nastavenia. */
@Composable
fun FavScreen() {
    val ctx = LocalContext.current
    val now by rememberNow()
    val ask = rememberLocationRequest(onDenied = { Device.locationDenied(ctx) })
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Logo(34.dp)
            Title(tr("Obľúbené", "Saved"))
        }
        val favs = App.places.filter { it.id in App.favs }
        if (favs.isEmpty()) Card {
            Text(
                tr("Zatiaľ nič. Svoju lekáreň alebo nemocnicu si uložíš v jej detaile tlačidlom Uložiť.", "Nothing yet. Save your pharmacy or hospital from its page."),
                color = C.Muted, fontSize = 15.sp, modifier = Modifier.padding(16.dp)
            )
        }
        favs.forEach { PlaceCard(it, now) }
        Card {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Heading(tr("Nastavenia", "Settings"))
                MenuRow(tr("Moja poloha", "My location"), if (App.fromGps) tr("zapnutá", "on") else tr("použiť GPS", "use GPS")) { ask() }
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Jazyk", "Language"), color = C.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    LangSwitch()
                }
                MenuRow(tr("Pridať chýbajúcu lekáreň alebo nemocnicu", "Add a missing place")) { Device.report(ctx, null) }
                MenuRow(tr("Ochrana súkromia", "Privacy policy")) {
                    Device.web(ctx, "https://github.com/sevcikjaroslav1-commits/LekarPlus/blob/main/PRIVACY.md")
                }
            }
        }
        Text(
            tr("Bez prihlásenia. Poloha a obľúbené ostávajú len v tvojom telefóne.", "No sign-in. Location and saved places stay on your phone."),
            color = C.Muted, fontSize = 13.sp
        )
        Text(
            tr("Lekárne, nemocnice a mapa: © prispievatelia OpenStreetMap (ODbL), Overture Maps Foundation, OpenMapTiles, OpenFreeMap. Pohotovosti lekární: e-VÚC.",
                "Pharmacies, hospitals and map: © OpenStreetMap contributors (ODbL), Overture Maps Foundation, OpenMapTiles, OpenFreeMap. Duty hours: e-VÚC.") +
                (if (App.updated.isNotEmpty()) "\n" + tr("Zoznam z ", "List from ") + date(App.updated) else "") + " · © VESPAL s. r. o.",
            color = C.Muted, fontSize = 13.sp, modifier = Modifier.clickable { Device.web(ctx, "https://www.openstreetmap.org/copyright") }
        )
    }
}

private fun date(iso: String): String = runCatching { LocalDate.parse(iso.take(10)).let { "${it.dayOfMonth}. ${it.monthValue}. ${it.year}" } }.getOrDefault(iso)

@Composable
private fun MenuRow(a: String, b: String = "", onClick: () -> Unit) {
    HorizontalDivider(color = C.Divider, modifier = Modifier.padding(top = 4.dp))
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 50.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(a, color = C.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
        if (b.isNotEmpty()) Text(b, color = C.Blue, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}
