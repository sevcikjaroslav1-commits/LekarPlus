package sk.vespal.lekar.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import sk.vespal.lekar.App
import sk.vespal.lekar.Device
import sk.vespal.lekar.Hours
import sk.vespal.lekar.Kind
import sk.vespal.lekar.Lang
import sk.vespal.lekar.Open
import sk.vespal.lekar.Place
import sk.vespal.lekar.tr
import java.time.LocalDateTime

/** Aktuálny čas, obnovuje sa každú pol minútu (kvôli „Otvorené“ a pohotovostiam). */
@Composable
fun rememberNow(): State<LocalDateTime> = produceState(LocalDateTime.now()) {
    while (true) {
        delay(30_000)
        value = LocalDateTime.now()
    }
}

fun km(d: Double): String = if (d < 10) "%.1f km".format(Lang.locale, d) else "%.0f km".format(Lang.locale, d)

fun count(n: Int, kind: Kind): String = if (Lang.isEn) "$n " + if (kind == Kind.PHARMACY) (if (n == 1) "pharmacy" else "pharmacies") else (if (n == 1) "hospital" else "hospitals")
else "$n " + if (kind == Kind.PHARMACY) (if (n == 1) "lekáreň" else if (n in 2..4) "lekárne" else "lekární") else (if (n == 1) "nemocnica" else if (n in 2..4) "nemocnice" else "nemocníc")

fun kindColor(k: Kind) = if (k == Kind.PHARMACY) C.Teal else C.Blue

/** Biely kríž lekárne alebo „H“ nemocnice. */
fun DrawScope.drawCross(c: Color, s: Float = size.minDimension) {
    val a = s * 0.18f
    val l = s * 0.62f
    val o = Offset((size.width - s) / 2, (size.height - s) / 2)
    val r = CornerRadius(a * 0.25f)
    drawRoundRect(c, o + Offset((s - a) / 2, (s - l) / 2), Size(a, l), r)
    drawRoundRect(c, o + Offset((s - l) / 2, (s - a) / 2), Size(l, a), r)
}

fun DrawScope.drawH(c: Color, s: Float = size.minDimension) {
    val o = Offset((size.width - s) / 2, (size.height - s) / 2)
    val w = s * 0.1f
    drawRoundRect(c, o + Offset(s * 0.14f, s * 0.14f), Size(s * 0.72f, s * 0.72f), CornerRadius(s * 0.16f), style = Stroke(w))
    drawLine(c, o + Offset(s * 0.38f, s * 0.32f), o + Offset(s * 0.38f, s * 0.68f), w, StrokeCap.Round)
    drawLine(c, o + Offset(s * 0.62f, s * 0.32f), o + Offset(s * 0.62f, s * 0.68f), w, StrokeCap.Round)
    drawLine(c, o + Offset(s * 0.38f, s * 0.5f), o + Offset(s * 0.62f, s * 0.5f), w, StrokeCap.Round)
}

/** Štvorček s krížom alebo H. Plný = má pohotovosť / urgentný príjem. */
@Composable
fun PlaceIcon(kind: Kind, strong: Boolean, size: Dp = 38.dp) {
    val main = kindColor(kind)
    Box(
        Modifier.size(size).background(if (strong) main else if (kind == Kind.PHARMACY) C.PharmSoft else C.HospSoft, RoundedCornerShape(size * 0.27f)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(size * 0.62f)) {
            val c = if (strong) Color.White else main
            if (kind == Kind.PHARMACY) drawCross(c) else drawH(c, this.size.minDimension * 1.15f)
        }
    }
}

@Composable
fun Pill(text: String, bg: Color, fg: Color, icon: ImageVector? = null) {
    Row(
        Modifier.background(bg, RoundedCornerShape(10.dp)).padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(15.dp))
        Text(text, color = fg, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Čo platí teraz: text, farba, bodka/mesiac. */
private class Status(val text: String, val fg: Color, val dot: Color?, val moon: Boolean = false)

private fun status(v: Place, now: LocalDateTime): Status {
    val st = v.hours?.at(now)
    if (v.isPharmacy) {
        v.dutyNow(now)?.let { return Status(tr("Pohotovosť do ", "On duty until ") + Hours.hm(it.endsAt()), C.Indigo, null, true) }
        if (v.hours?.nonstop == true) return Status(tr("Nonstop 24/7", "Open 24/7"), C.Indigo, null, true)
    } else if (v.emergency) {
        return Status(tr("Urgentný príjem 24/7", "Emergency dept. 24/7"), C.RedText, Color(0xFFD1453B))
    }
    if (st?.state == Open.YES) return Status(st.until?.let { tr("Otvorené do ", "Open until ") + Hours.hm(it) } ?: tr("Otvorené", "Open"), C.GreenText, Color(0xFF1FAE7E))
    v.dutyToday(now)?.let { return Status(tr("Pohotovosť dnes ", "On duty today ") + Hours.hm(it.from) + " – " + Hours.hm(it.endsAt()), C.Indigo, null, true) }
    return when (st?.state) {
        Open.NO -> Status(tr("Zatvorené", "Closed"), C.Muted, Color(0xFF8A95A2))
        else -> Status(if (v.isPharmacy) tr("Hodiny neuvedené", "Hours unknown") else tr("Nemocnica", "Hospital"), C.Muted, Color(0xFFC3CAD3))
    }
}

/** Má lekáreň teraz alebo dnes pohotovosť (plná ikonka, zvýraznenie). */
fun strong(v: Place, now: LocalDateTime) = if (v.isPharmacy) v.dutyToday(now) != null || v.hours?.nonstop == true else v.emergency

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatusPills(v: Place, now: LocalDateTime) {
    val s = status(v, now)
    val dist = App.dist(v)?.let { " • " + km(it) } ?: ""
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Pill(s.text + dist, Color.White, if (s.moon) C.Indigo else s.fg, if (s.moon) Icons.Rounded.NightsStay else null)
        if (v.unsure) Pill(tr("Over telefonicky", "Call to check"), Color(0xFFFFF0D6), Color(0xFF7A4B00))
    }
}

@Composable
fun BigButton(
    text: String, color: Color, modifier: Modifier = Modifier, icon: ImageVector? = null,
    height: Dp = 44.dp, size: Int = 15, textColor: Color = Color.White, onClick: () -> Unit
) {
    Row(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = height)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, null, tint = textColor, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(text, color = textColor, fontSize = size.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Zavolať (alebo web, keď telefón nepoznáme) + Trasa. */
@Composable
fun Actions(v: Place, height: Dp = 44.dp, size: Int = 15) {
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CallButton(v, height, size)
        BigButton(tr("Trasa", "Route"), C.Blue, Modifier.weight(1f), Icons.Rounded.NearMe, height, size) { Device.navigate(ctx, v) }
    }
}

@Composable
private fun RowScope.CallButton(v: Place, height: Dp, size: Int) {
    val ctx = LocalContext.current
    when {
        v.phone.isNotEmpty() ->
            BigButton(tr("Volať", "Call"), C.Green, Modifier.weight(1f), Icons.Rounded.Call, height, size) { Device.call(ctx, v) }
        v.web.isNotEmpty() ->
            BigButton(tr("Web", "Website"), C.Teal, Modifier.weight(1f), Icons.Rounded.Language, height, size) { Device.web(ctx, v.web) }
        else -> Box(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(C.Soft)
                .heightIn(min = height),
            contentAlignment = Alignment.Center
        ) { Text(tr("Bez telefónu", "No phone"), color = C.Muted, fontSize = 14.sp) }
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .fillMaxWidth()
            .shadow(2.dp, shape)
            .background(C.Surface, shape)
    ) { content() }
}

/** Nízka karta: ikonka a vzdialenosť vľavo, údaje v strede, Volať a Trasa vpravo. */
@Composable
fun PlaceCard(v: Place, now: LocalDateTime) {
    val ctx = LocalContext.current
    Card {
        Row(
            Modifier
                .clip(RoundedCornerShape(14.dp))
                .clickable { App.detail = v }
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(Modifier.width(46.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                PlaceIcon(v.kind, strong(v, now))
                App.dist(v)?.let { Text(km(it), color = C.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(v.shortName, color = C.Text, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                StatusLine(v, now)
                Text(v.cityFirst, color = C.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                when {
                    v.phone.isNotEmpty() -> MiniAction(Icons.Rounded.Call, tr("Volať", "Call"), C.Green) { Device.call(ctx, v) }
                    v.web.isNotEmpty() -> MiniAction(Icons.Rounded.Language, "Web", C.Teal) { Device.web(ctx, v.web) }
                    else -> MiniAction(Icons.Rounded.Call, tr("Bez tel.", "No tel."), C.Soft, C.Muted, null)
                }
                MiniAction(Icons.Rounded.NearMe, tr("Trasa", "Route"), C.Blue) { Device.navigate(ctx, v) }
            }
        }
    }
}

@Composable
private fun MiniAction(icon: ImageVector, label: String, bg: Color, fg: Color = Color.White, onClick: (() -> Unit)?) {
    Column(
        Modifier
            .clip(RoundedCornerShape(11.dp))
            .background(bg)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .size(width = 45.dp, height = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
        Text(label, color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}

/** „Pohotovosť do 22:00“, „Otvorené do 17:00“ a podobne, v jednom riadku. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatusLine(v: Place, now: LocalDateTime) {
    val s = status(v, now)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (s.moon) Icon(Icons.Rounded.NightsStay, null, tint = C.Indigo, modifier = Modifier.size(14.dp))
            else Box(Modifier.size(8.dp).background(s.dot ?: C.Muted, CircleShape))
            Text(" " + s.text, color = s.fg, fontSize = 13.sp, fontWeight = if (s.moon) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
        }
        if (v.unsure) Tag(tr("Over telefonicky", "Call to check"), Color(0xFFFFF0D6), Color(0xFF7A4B00))
    }
}

@Composable
private fun Tag(t: String, bg: Color, fg: Color) = Text(
    t, color = fg, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
    modifier = Modifier.background(bg, RoundedCornerShape(7.dp)).padding(horizontal = 6.dp, vertical = 1.dp)
)

/** Rad tlačidiel, z ktorých je vybrané jedno. */
@Composable
fun <T> Segments(
    items: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, firstWeight: Float = 1f, size: Int = 14,
    accent: Color = C.Teal, height: Dp = 38.dp, onPick: (T) -> Unit
) {
    Row(
        modifier.fillMaxWidth().background(Color(0xFFE9EEF5), RoundedCornerShape(11.dp)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        items.forEachIndexed { i, (value, label) ->
            val on = value == selected
            Box(
                Modifier
                    .weight(if (i == 0) firstWeight else 1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (on) accent else Color.Transparent)
                    .selectable(on, role = Role.RadioButton) { onPick(value) }
                    .height(height),
                contentAlignment = Alignment.Center
            ) {
                Text(label, color = if (on) Color.White else C.Text, fontSize = size.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Veľký prepínač Lekárne / Nemocnice. */
@Composable
fun KindSwitch(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    Row(
        modifier.fillMaxWidth().background(Color(0xFFE9EEF5), RoundedCornerShape(12.dp)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        listOf(Kind.PHARMACY to tr("Lekárne", "Pharmacies"), Kind.HOSPITAL to tr("Nemocnice", "Hospitals")).forEach { (k, label) ->
            val on = App.kind == k
            Row(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (on) kindColor(k) else Color.Transparent)
                    .selectable(on, role = Role.Tab) { App.pickKind(ctx, k) }
                    .height(42.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
            ) {
                Canvas(Modifier.size(18.dp)) {
                    val c = if (on) Color.White else C.Text
                    if (k == Kind.PHARMACY) drawCross(c, size.minDimension * 1.25f) else drawH(c, size.minDimension * 1.25f)
                }
                Spacer(Modifier.width(7.dp))
                Text(label, color = if (on) Color.White else C.Text, fontSize = 15.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

/** Logo Lekár+: zelený štvorec, biele L a červený plus. */
@Composable
fun Logo(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension
        drawRoundRect(C.Teal, size = Size(s, s), cornerRadius = CornerRadius(s * 0.25f))
        val w = s * 0.125f
        drawLine(Color.White, Offset(s * 0.29f, s * 0.23f), Offset(s * 0.29f, s * 0.73f), w, StrokeCap.Round)
        drawLine(Color.White, Offset(s * 0.29f, s * 0.73f), Offset(s * 0.58f, s * 0.73f), w, StrokeCap.Round)
        val p = s * 0.115f
        drawLine(C.Plus, Offset(s * 0.70f, s * 0.19f), Offset(s * 0.70f, s * 0.48f), p, StrokeCap.Round)
        drawLine(C.Plus, Offset(s * 0.555f, s * 0.335f), Offset(s * 0.845f, s * 0.335f), p, StrokeCap.Round)
    }
}

@Composable
fun Title(text: String) = Text(text, color = C.Text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
