package sk.vespal.lekar

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

enum class Open { YES, NO, UNKNOWN }

/** @param until minúta dňa, keď sa zatvára (iba pri YES a ak nejde o nonstop). */
data class OpenState(val state: Open, val until: Int? = null)

/**
 * Otváracie hodiny v zápise OpenStreetMap, napr. "Mo-Fr 08:00-12:00,13:00-17:00; Sa 08:00-12:00; PH off".
 * Čomu nerozumieme (mesiace, týždne, "podľa dohody"), to radšej označíme ako neznáme.
 */
class Hours private constructor(
    val nonstop: Boolean,
    /** Index 0 = pondelok. null = deň nie je uvedený. */
    private val week: List<List<IntRange>?>,
    private val holiday: List<IntRange>?,
    private val holidayKnown: Boolean
) {
    fun ranges(day: Int): List<IntRange> = week[day] ?: emptyList()

    fun at(now: LocalDateTime): OpenState {
        if (nonstop) return OpenState(Open.YES)
        val date = now.toLocalDate()
        val min = now.hour * 60 + now.minute
        // včerajšia služba cez polnoc
        forDate(date.minusDays(1))?.firstOrNull { min + DAY < it.last }?.let { return OpenState(Open.YES, it.last - DAY) }
        val today = forDate(date) ?: return OpenState(Open.UNKNOWN)
        val r = today.firstOrNull { min >= it.first && min < it.last } ?: return OpenState(Open.NO)
        return OpenState(Open.YES, r.last % DAY)
    }

    private fun forDate(d: LocalDate): List<IntRange>? {
        if (isHoliday(d)) return if (holidayKnown) holiday ?: emptyList() else null
        return week[d.dayOfWeek.value - 1] ?: emptyList()
    }

    companion object {
        private const val DAY = 1440
        private val DAYS = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")
        private const val D = "(?:Mo|Tu|We|Th|Fr|Sa|Su|PH)"
        private val TIME = Regex("(\\d{1,2}):(\\d{2})\\s*-\\s*(\\d{1,2}):(\\d{2})")
        private val RULE = Regex("^($D(?:\\s*[-,]\\s*$D)*)?\\s*:?\\s*(.*)$")

        fun parse(src: String?): Hours? {
            val s = src?.trim()?.replace('–', '-')?.replace(Regex("\"[^\"]*\""), "")?.trim() ?: return null
            if (s.isEmpty() || "||" in s) return null
            if (s == "24/7" || s == "Mo-Su 00:00-24:00" || s == "00:00-24:00") {
                return Hours(true, List(7) { listOf(0..DAY) }, listOf(0..DAY), true)
            }
            val week = MutableList<List<IntRange>?>(7) { null }
            var ph: List<IntRange>? = null
            var phKnown = false
            for (block in s.split(';')) {
                for ((i, part) in splitAdditive(block).withIndex()) {
                    if (part.isBlank()) continue
                    val m = RULE.find(part.trim()) ?: return null
                    val body = m.groupValues[2].trim()
                    val off = body == "off" || body == "closed"
                    val times = if (off) emptyList() else times(body) ?: return null
                    val (days, isPh) = days(m.groupValues[1])
                    for (d in days) week[d] = if (i > 0 && !off) (week[d] ?: emptyList()) + times else times
                    if (isPh) {
                        ph = if (i > 0 && !off) (ph ?: emptyList()) + times else times
                        phKnown = true
                    }
                }
            }
            if (week.all { it == null }) return null
            return Hours(false, week.map { l -> l?.sortedBy { it.first } }, ph, phKnown)
        }

        /** "Mo 08:00-12:00, Tu 09:00-13:00" -> dve pravidlá; "Mo,Tu 08:00-12:00,13:00-15:00" ostáva jedno. */
        private fun splitAdditive(block: String): List<String> {
            val out = mutableListOf<String>()
            for (chunk in block.split(',')) {
                val startsWithDay = Regex("^\\s*$D").containsMatchIn(chunk)
                if (out.isNotEmpty() && !(startsWithDay && (':' in out.last() || out.last().trim().endsWith("off")))) {
                    out[out.size - 1] = out.last() + "," + chunk
                } else out += chunk
            }
            return out
        }

        private fun times(body: String): List<IntRange>? {
            if (body.isEmpty()) return null
            val rest = TIME.replace(body, "").replace(Regex("[,\\s]|open"), "")
            if (rest.isNotEmpty()) return null
            val l = TIME.findAll(body).map {
                val (a, b, c, d) = it.destructured
                val from = a.toInt() * 60 + b.toInt()
                var to = c.toInt() * 60 + d.toInt()
                if (to <= from) to += DAY
                from..to
            }.toList()
            return l.ifEmpty { null }
        }

        private fun days(spec: String): Pair<Set<Int>, Boolean> {
            if (spec.isBlank()) return (0..6).toSet() to false
            val out = mutableSetOf<Int>()
            var ph = false
            for (p in spec.replace(" ", "").split(',')) {
                if (p == "PH") { ph = true; continue }
                val ab = p.split('-')
                val a = DAYS.indexOf(ab[0])
                val b = DAYS.indexOf(ab.last())
                if (a < 0 || b < 0) continue
                var i = a
                out += i
                while (i != b) { i = (i + 1) % 7; out += i }
            }
            return out to ph
        }

        private val FIXED = setOf(101, 106, 501, 508, 705, 829, 901, 915, 1101, 1117, 1224, 1225, 1226)

        /** Dni pracovného pokoja na Slovensku (na nich treba hodiny vždy overiť). */
        fun isHoliday(d: LocalDate): Boolean {
            if (d.monthValue * 100 + d.dayOfMonth in FIXED) return true
            val e = easter(d.year)
            return d == e.minusDays(2) || d == e.plusDays(1) || (d == e && d.dayOfWeek == DayOfWeek.SUNDAY)
        }

        private fun easter(y: Int): LocalDate {
            val a = y % 19; val b = y / 100; val c = y % 100
            val h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30
            val l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7
            val m = (a + 11 * h + 22 * l) / 451
            val n = h + l - 7 * m + 114
            return LocalDate.of(y, n / 31, n % 31 + 1)
        }

        fun hm(min: Int): String = "%d:%02d".format((min / 60).let { if (it > 24) it - 24 else it }, min % 60)
    }
}
