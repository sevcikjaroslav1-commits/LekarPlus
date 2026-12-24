package sk.vespal.lekar.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import sk.vespal.lekar.App
import sk.vespal.lekar.Device
import sk.vespal.lekar.LOCATION_PERMISSIONS
import sk.vespal.lekar.tr

enum class Tab { MAP, ALL, EMERGENCY, FAV }

@Composable
fun AppRoot() {
    if (!App.started) {
        Welcome()
        return
    }
    var tab by rememberSaveable { mutableStateOf(Tab.MAP) }
    val view = LocalView.current
    val dark = App.detail != null || tab == Tab.EMERGENCY
    SideEffect {
        (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view).isAppearanceLightStatusBars = !dark }
    }
    BackHandler(tab != Tab.MAP) { tab = Tab.MAP }
    Box(Modifier.fillMaxSize().background(C.Bg)) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                // Mapa ostáva načítaná aj pod ostatnými záložkami, inak by sa pri každom návrate vytvárala odznova.
                Box(if (tab == Tab.MAP) Modifier else Modifier.clearAndSetSemantics {}) { MapScreen() }
                if (tab != Tab.MAP) {
                    Box(Modifier.fillMaxSize().background(C.Bg).pointerInput(Unit) {}) {
                        when (tab) {
                            Tab.ALL -> AllScreen()
                            Tab.EMERGENCY -> EmergencyScreen()
                            else -> FavScreen()
                        }
                    }
                }
            }
            BottomNav(tab) { tab = it }
        }
        App.detail?.let { DetailScreen(it) }
    }
}

/** Požiada o polohu; po odmietnutí zavolá onDenied. */
@Composable
fun rememberLocationRequest(onGranted: () -> Unit = {}, onDenied: () -> Unit = {}): () -> Unit {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) {
            Device.locate(ctx.applicationContext)
            onGranted()
        } else onDenied()
    }
    return {
        if (Device.hasLocation(ctx)) {
            if (Device.locationOn(ctx)) Device.locate(ctx.applicationContext) else Device.openLocationSettings(ctx)
            onGranted()
        } else launcher.launch(LOCATION_PERMISSIONS)
    }
}

@Composable
private fun Welcome() {
    val ctx = LocalContext.current
    val ask = rememberLocationRequest({ App.start(ctx) }, { App.start(ctx) })
    Column(
        Modifier
            .fillMaxSize()
            .background(C.Krem)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        LangSwitch(Modifier.align(Alignment.End))
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Logo(150.dp)
                Text(
                    buildAnnotatedString { append("Lekár"); withStyle(SpanStyle(color = C.Plus)) { append("+") } },
                    color = C.Text, fontSize = 52.sp, fontWeight = FontWeight.ExtraBold
                )
                Text(tr("Lekárne a nemocnice v okolí", "Pharmacies and hospitals nearby"), color = C.Muted, fontSize = 18.sp, textAlign = TextAlign.Center)
            }
        }
        Text(
            tr("Povoľ polohu a ukážeme ti najbližšiu lekáreň s pohotovosťou aj nemocnicu.", "Allow location and we will show the nearest pharmacy on duty and hospital."),
            color = C.Text, fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 12.dp)
        )
        BigButton(tr("Povoliť polohu", "Allow location"), C.Teal, Modifier.fillMaxWidth(), height = 54.dp, size = 17) { ask() }
        BigButton(
            tr("Pokračovať bez polohy", "Continue without location"), C.Krem,
            Modifier.fillMaxWidth().border(1.dp, C.Teal, RoundedCornerShape(10.dp)), height = 54.dp, size = 17, textColor = C.TealDark
        ) { App.start(ctx) }
        Text(
            tr("Bez registrácie a prihlásenia. Poloha ostáva v telefóne.", "No sign-up. Your location stays on your phone."),
            color = C.Muted, fontSize = 13.sp, textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun BottomNav(current: Tab, onSelect: (Tab) -> Unit) {
    Column(Modifier.fillMaxWidth().background(C.Surface).navigationBarsPadding()) {
        HorizontalDivider(color = C.Divider, thickness = 1.dp)
        Row(Modifier.fillMaxWidth().height(64.dp)) {
            NavItem(Icons.Rounded.Map, tr("Mapa", "Map"), current == Tab.MAP) { onSelect(Tab.MAP) }
            NavItem(Icons.AutoMirrored.Rounded.List, tr("Zoznam", "List"), current == Tab.ALL) { onSelect(Tab.ALL) }
            NavItem(Icons.Outlined.NightsStay, tr("Pohotovosť", "On duty"), current == Tab.EMERGENCY, C.Indigo) { onSelect(Tab.EMERGENCY) }
            NavItem(Icons.Outlined.FavoriteBorder, tr("Obľúbené", "Saved"), current == Tab.FAV) { onSelect(Tab.FAV) }
        }
    }
}

@Composable
private fun RowScope.NavItem(icon: ImageVector, label: String, selected: Boolean, active: Color = C.Teal, onClick: () -> Unit) {
    val color = if (selected) active else C.Muted
    Column(
        Modifier.weight(1f).fillMaxWidth().selectable(selected, role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.fillMaxWidth().height(3.dp).background(if (selected) active else Color.Transparent))
        Spacer(Modifier.height(8.dp))
        Icon(icon, null, tint = color, modifier = Modifier.size(26.dp))
        Text(label, color = color, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
    }
}
