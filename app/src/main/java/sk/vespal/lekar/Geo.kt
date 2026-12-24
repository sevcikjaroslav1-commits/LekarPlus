package sk.vespal.lekar

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class Pos(val lat: Double, val lon: Double)

private const val RAD = PI / 180

/** Vzdušná vzdialenosť v km. */
fun distKm(a: Pos, b: Pos): Double {
    val h = sin((b.lat - a.lat) * RAD / 2).pow(2) +
        cos(a.lat * RAD) * cos(b.lat * RAD) * sin((b.lon - a.lon) * RAD / 2).pow(2)
    return 12742 * asin(sqrt(h.coerceIn(0.0, 1.0)))
}

/** Body kružnice okolo stredu (pre okruh na mape). */
fun ring(c: Pos, km: Double, n: Int = 90): List<Pos> = (0..n).map {
    val t = 2 * PI * (it % n) / n
    Pos(c.lat + km / 111.2 * sin(t), c.lon + km / (111.2 * cos(c.lat * RAD)) * cos(t))
}

fun fold(s: String): String =
    java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
