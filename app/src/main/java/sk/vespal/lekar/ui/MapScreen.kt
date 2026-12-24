package sk.vespal.lekar.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sk.vespal.lekar.App
import sk.vespal.lekar.Device
import sk.vespal.lekar.Kind
import sk.vespal.lekar.fold
import sk.vespal.lekar.tr

@Composable
fun MapScreen() {
    val ctx = LocalContext.current
    val now by rememberNow()
    var picking by remember { mutableStateOf(false) }
    val center = App.center
    val radius = if (center == null) 0 else App.radius
    val kind = App.kind
    val shown = remember(App.places, App.duties, kind, center, radius, App.onlyOpen, App.onlyDuty, App.onlyNonstop, App.onlyEr, now) { App.visible(now) }

    val listState = rememberLazyListState()
    LaunchedEffect(kind, center, radius, App.onlyOpen, App.onlyDuty, App.onlyNonstop, App.onlyEr) { listState.scrollToItem(0) }
    val mapHeight = (LocalConfiguration.current.screenHeightDp * 0.25f).dp.coerceIn(160.dp, 290.dp)

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .background(C.Surface)
                .statusBarsPadding()
                .padding(start = 12.dp, end = 12.dp, top = 3.dp, bottom = 9.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Header { picking = true }
            KindSwitch()
            Segments(
                listOf(20 to "20 km", 50 to "50 km", 100 to "100 km", 0 to tr("Celé SR", "All SK")), radius,
                accent = kindColor(kind), height = 36.dp
            ) { r ->
                if (r == 0 && center == null) return@Segments
                App.pickRadius(ctx, r)
                if (center == null) picking = true // bez polohy okruh nemá stred
            }
        }
        MapPane(shown, now, center, radius, App.fromGps, { App.detail = it }, Modifier.fillMaxWidth().height(mapHeight).clipToBounds())
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                if (kind == Kind.PHARMACY) {
                    Chip(tr("Otvorené", "Open"), App.onlyOpen, Color(0xFF1FAE7E)) { App.onlyOpen = it }
                    Chip(tr("Pohotovosť", "On duty"), App.onlyDuty, C.Indigo, C.Indigo) { App.onlyDuty = it }
                    Chip("24/7", App.onlyNonstop, C.Indigo, C.Indigo) { App.onlyNonstop = it }
                } else {
                    Chip(tr("Urgentný príjem", "Emergency dept."), App.onlyEr, Color(0xFFD1453B), C.Blue) { App.onlyEr = it }
                }
            }
            if (kind == Kind.HOSPITAL) Text(count(shown.size, kind), color = C.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, maxLines = 1)
        }
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f), state = listState,
            contentPadding = PaddingValues(12.dp, 2.dp, 12.dp, 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (shown.isEmpty() && App.places.isNotEmpty()) item { Empty(radius) }
            items(shown, key = { it.id }) { PlaceCard(it, now) }
        }
    }
    if (picking) PlaceDialog { picking = false }
}

private fun filtered() = App.onlyOpen || App.onlyDuty || App.onlyNonstop || App.onlyEr

@Composable
private fun Empty(radius: Int) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            if (filtered()) tr("S týmto filtrom sa v okruhu nič nenašlo.", "Nothing matches this filter here.")
            else tr("V tomto okruhu nič nepoznáme.", "We know of nothing in this radius."),
            color = C.Muted, fontSize = 15.sp, textAlign = TextAlign.Center
        )
        if (radius in 1..99) {
            val next = if (radius == 20) 50 else 100
            BigButton(tr("Hľadať do $next km", "Search within $next km"), kindColor(App.kind), Modifier.width(220.dp)) { App.pickRadius(ctx, next) }
        }
        if (filtered()) {
            BigButton(tr("Vypnúť filter", "Clear filter"), C.Soft, Modifier.width(220.dp), textColor = C.Text) {
                App.onlyOpen = false; App.onlyDuty = false; App.onlyNonstop = false; App.onlyEr = false
            }
        }
    }
}

@Composable
private fun Header(onChange: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Logo(38.dp)
        Column(Modifier.weight(1f)) {
            Text(
                when {
                    App.center == null && App.kind == Kind.PHARMACY -> tr("Lekárne na Slovensku", "Pharmacies in Slovakia")
                    App.center == null -> tr("Nemocnice na Slovensku", "Hospitals in Slovakia")
                    App.kind == Kind.PHARMACY -> tr("Lekárne v okolí", "Pharmacies nearby")
                    else -> tr("Nemocnice v okolí", "Hospitals nearby")
                },
                color = C.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                when {
                    App.locating && App.center == null -> tr("Zisťujem polohu…", "Finding your location…")
                    App.center == null -> tr("Vyber polohu alebo mesto", "Choose location or town")
                    App.centerName.isEmpty() -> tr("Moja poloha", "My location")
                    else -> App.centerName + tr(" a okolie", " and nearby")
                },
                color = C.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            Modifier
                .clip(shape)
                .background(C.Field)
                .border(1.dp, C.Line, shape)
                .clickable(role = Role.Button, onClick = onChange)
                .height(42.dp)
                .padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (App.locating) CircularProgressIndicator(Modifier.size(17.dp), color = C.Accent, strokeWidth = 2.dp)
            else Icon(Icons.Rounded.MyLocation, null, tint = C.Teal, modifier = Modifier.size(18.dp))
            Text(tr("Zmeniť", "Change"), color = C.TealDark, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
private fun Chip(text: String, on: Boolean, dot: Color, active: Color = C.Teal, onChange: (Boolean) -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier
            .clip(shape)
            .background(if (on) active else C.Surface)
            .border(1.dp, if (on) active else C.Line, shape)
            .toggleable(on, role = Role.Checkbox, onValueChange = onChange)
            .height(36.dp)
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(Modifier.size(9.dp).background(if (on) Color.White else dot, CircleShape))
        Text(text, color = if (on) Color.White else C.Text, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** Voľba stredu hľadania: GPS, celé Slovensko alebo mesto. */
@Composable
private fun PlaceDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    var q by remember { mutableStateOf("") }
    var denied by remember { mutableStateOf(false) }
    val ask = rememberLocationRequest(onClose) { denied = true }
    val towns = remember(q, App.towns) { if (q.isBlank()) emptyList() else fold(q.trim()).let { f -> App.towns.filter { fold(it.name).startsWith(f) } + App.towns.filter { f in fold(it.name) && !fold(it.name).startsWith(f) } }.take(30) }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = C.Surface,
        confirmButton = { TextButton(onClose) { Text(tr("Zavrieť", "Close")) } },
        title = { Text(tr("Kde hľadať?", "Where to search?"), fontSize = 20.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Choice(Icons.Rounded.MyLocation, tr("Moja poloha (GPS)", "My location (GPS)")) { ask() }
                if (denied) {
                    Text(
                        tr("Poloha je zakázaná. Povolíš ju v nastaveniach aplikácie.", "Location is blocked. Allow it in app settings."),
                        color = C.RedText, fontSize = 14.sp
                    )
                    TextButton({ Device.openSettings(ctx) }) { Text(tr("Otvoriť nastavenia", "Open settings")) }
                }
                Choice(Icons.Rounded.Public, tr("Celé Slovensko", "All of Slovakia")) { App.wholeCountry(); onClose() }
                OutlinedTextField(
                    q, { q = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(tr("Alebo napíš mesto", "Or type a town")) }
                )
                LazyColumn(Modifier.heightIn(max = 220.dp)) {
                    items(towns) { t ->
                        Text(
                            t.name, color = C.Text, fontSize = 16.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { App.moveTo(t.pos, gps = false, name = t.name); onClose() }
                                .padding(vertical = 13.dp, horizontal = 4.dp)
                        )
                    }
                }
            }
        }
    )
}

@Composable
private fun Choice(icon: ImageVector, text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(C.Soft)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 50.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, null, tint = C.Teal)
        Text(text, color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}
