package sk.vespal.lekar.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sk.vespal.lekar.Lang

private val SkBlue = Color(0xFF0B4EA2)
private val SkRed = Color(0xFFEE1C25)
private val UkBlue = Color(0xFF012169)
private val UkRed = Color(0xFFC8102E)
private val FlagEdge = Color(0x1F000000)

/** Slovenská vlajka (zjednodušený znak pre malú veľkosť). */
@Composable
fun SkFlag(modifier: Modifier = Modifier) {
    Canvas(
        modifier
            .size(width = 24.dp, height = 16.dp)
            .clip(RoundedCornerShape(3.dp))
    ) {
        val h = size.height / 3f
        drawRect(Color.White, size = Size(size.width, h))
        drawRect(SkBlue, topLeft = Offset(0f, h), size = Size(size.width, h))
        drawRect(SkRed, topLeft = Offset(0f, 2 * h), size = Size(size.width, h))
        val s = size.width / 9f
        val shield = Path().apply {
            moveTo(1.45f * s, 1.15f * s)
            lineTo(3.95f * s, 1.15f * s)
            lineTo(3.95f * s, 3.15f * s)
            cubicTo(3.95f * s, 4.25f * s, 3.3f * s, 4.8f * s, 2.7f * s, 5.1f * s)
            cubicTo(2.1f * s, 4.8f * s, 1.45f * s, 4.25f * s, 1.45f * s, 3.15f * s)
            close()
        }
        drawPath(shield, SkRed)
        drawPath(shield, Color.White, style = Stroke(width = 0.18f * s))
        val w = 0.24f * s
        drawLine(Color.White, Offset(2.7f * s, 1.55f * s), Offset(2.7f * s, 3.7f * s), strokeWidth = w)
        drawLine(Color.White, Offset(2.25f * s, 2.1f * s), Offset(3.15f * s, 2.1f * s), strokeWidth = w)
        drawLine(Color.White, Offset(2.05f * s, 2.7f * s), Offset(3.35f * s, 2.7f * s), strokeWidth = w)
        val hills = Path().apply {
            moveTo(1.75f * s, 3.95f * s)
            cubicTo(2.3f * s, 3.55f * s, 3.1f * s, 3.55f * s, 3.65f * s, 3.95f * s)
            lineTo(3.2f * s, 4.55f * s)
            lineTo(2.2f * s, 4.55f * s)
            close()
        }
        drawPath(hills, SkBlue)
        drawRect(FlagEdge, style = Stroke(width = 1.dp.toPx()))
    }
}

/** Vlajka Spojeného kráľovstva pre angličtinu. */
@Composable
fun UkFlag(modifier: Modifier = Modifier) {
    Canvas(
        modifier
            .size(width = 24.dp, height = 16.dp)
            .clip(RoundedCornerShape(3.dp))
    ) {
        val sx = size.width / 60f
        val sy = size.height / 40f
        drawRect(UkBlue)
        val tl = Offset(0f, 0f)
        val br = Offset(size.width, size.height)
        val tr = Offset(size.width, 0f)
        val bl = Offset(0f, size.height)
        drawLine(Color.White, tl, br, strokeWidth = 8f * sy)
        drawLine(Color.White, tr, bl, strokeWidth = 8f * sy)
        drawLine(UkRed, tl, br, strokeWidth = 3f * sy)
        drawLine(UkRed, tr, bl, strokeWidth = 3f * sy)
        drawLine(Color.White, Offset(30f * sx, 0f), Offset(30f * sx, size.height), strokeWidth = 12f * sy)
        drawLine(Color.White, Offset(0f, 20f * sy), Offset(size.width, 20f * sy), strokeWidth = 12f * sy)
        drawLine(UkRed, Offset(30f * sx, 0f), Offset(30f * sx, size.height), strokeWidth = 7f * sy)
        drawLine(UkRed, Offset(0f, 20f * sy), Offset(size.width, 20f * sy), strokeWidth = 7f * sy)
        drawRect(FlagEdge, style = Stroke(width = 1.dp.toPx()))
    }
}

/** Prepínač jazyka s vlajočkami SK / EN. */
@Composable
fun LangSwitch(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    Row(
        modifier
            .clip(RoundedCornerShape(22.dp))
            .background(C.Soft)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        LangChip(selected = !Lang.isEn, label = "SK", onClick = { Lang.set(ctx, "sk") }) { SkFlag() }
        LangChip(selected = Lang.isEn, label = "EN", onClick = { Lang.set(ctx, "en") }) { UkFlag() }
    }
}

@Composable
private fun LangChip(selected: Boolean, label: String, onClick: () -> Unit, flag: @Composable () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier
            .then(if (selected) Modifier.shadow(2.dp, shape) else Modifier)
            .clip(shape)
            .background(if (selected) C.Surface else C.Soft)
            .clickable(onClick = onClick)
            .height(36.dp)
            .padding(start = 8.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        flag()
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) C.Text else C.Muted
        )
    }
}
