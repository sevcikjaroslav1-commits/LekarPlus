package sk.vespal.lekar.ui

import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import androidx.compose.ui.text.TextStyle
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object C {
    val Bg = Color(0xFFF1F5FB)
    val Surface = Color.White
    val Soft = Color(0xFFEEF2F8)
    val Field = Color(0xFFF7F9FC)
    val Line = Color(0xFFCFD6E2)
    val Divider = Color(0xFFE1E6EE)
    val Text = Color(0xFF1B2230)
    val Muted = Color(0xFF556073)
    // Lekár+: zelená lekární, modrá nemocníc, tmavomodrá (indigo) pohotovosti
    val Teal = Color(0xFF0B7F5C)
    val TealDark = Color(0xFF075E44)
    val Accent = Color(0xFF12A06F)
    val Indigo = Color(0xFF3730A3)
    val IndigoSoft = Color(0xFFE8E7FB)
    val HospSoft = Color(0xFFE4EDFA)
    val PharmSoft = Color(0xFFE3F2EC)
    val Plus = Color(0xFFF43F5E)
    val Green = Color(0xFF0B7F5C)
    val GreenSoft = Color(0xFFDCF3E8)
    val GreenText = Color(0xFF0A6350)
    val Blue = Color(0xFF1F68CF)
    val Red = Color(0xFFB3261E)
    val RedSoft = Color(0xFFFDE3E2)
    val RedText = Color(0xFFB3302C)
    val Grey = Color(0xFFE6EAEB)
    val Krem = Color(0xFFF5F4EE)
    val Thumb = Color(0xFFE3F2EC)
}

@Composable
fun LkTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = C.Teal, onPrimary = Color.White, background = C.Bg, surface = C.Surface,
            onSurface = C.Text, onBackground = C.Text, surfaceContainerHigh = C.Surface, outline = C.Line
        ),
    ) {
        // Bez roztiahnutých písmen a vysokých riadkov. Nie cez Typography: textové polia Materialu nevedia spojiť em a sp.
        CompositionLocalProvider(LocalTextStyle provides TextStyle(fontSize = 16.sp, lineHeight = 1.25.em, letterSpacing = 0.sp), content = content)
    }
}
