package cl.autoscan.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.dp
import cl.autoscan.app.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val e = (application as App).engine
        setContent {
            val s by e.settings.collectAsState(); val link by e.link.collectAsState()
            val light = LOOKS.firstOrNull { it.id == s.theme }?.light == true
            LaunchedEffect(light) { val t = android.graphics.Color.TRANSPARENT; val st = if (light) SystemBarStyle.light(t, t) else SystemBarStyle.dark(t); enableEdgeToEdge(st, st) }
            LaunchedEffect(link is Link.On) { if (link is Link.On) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            Root(e)
        }
    }
}

sealed interface Screen {
    data object Dash : Screen; data object Diag : Screen; data object Car : Screen; data object Trips : Screen; data object More : Screen
    data object Connect : Screen; data object Hud : Screen; data object Tiles : Screen; data object Codes : Screen; data object EditCar : Screen; data object Catalog : Screen; data object Accel : Screen
    data object Themes : Screen; data object Alerts : Screen; data object Console : Screen; data object About : Screen; data object Tests : Screen; data object Compare : Screen; data object Adapter : Screen; data object Graphs : Screen; data class Session(val trip: Trip) : Screen; data class Chart(val id: Int) : Screen
}

@Composable fun Root(e: Engine, start: Screen = Screen.Dash) {
    val s by e.settings.collectAsState(); val alert by e.alert.collectAsState()
    var stack by remember { mutableStateOf(if (start == Screen.Dash) listOf(start) else listOf(Screen.Dash, start)) }
    val online by e.askOnline.collectAsState(); val snack = remember { SnackbarHostState() }; val sc = rememberCoroutineScope()
    val go: (Screen) -> Unit = { if (stack.last() != it) stack = stack + it }
    val back: () -> Unit = { if (stack.size > 1) stack = stack.dropLast(1) }
    val say: (String) -> Unit = { m -> sc.launch { snack.currentSnackbarData?.dismiss(); snack.showSnackbar(m, duration = SnackbarDuration.Long) } }
    BackHandler(stack.size > 1, back)
    AutoTheme(s.theme) {
        val now = stack.last()
        if (online) Ask("¿Identificar autos por internet?", "La app no conoce este VIN sin conexión. Puede consultarlo en vPIC, la base pública de la agencia de seguridad vial de EE. UU. Solo se envía el VIN. Se pregunta una vez y luego es automático.", "Identificar", onNo = { e.allowOnline(false) }) { e.allowOnline(true) }
        if (now == Screen.Hud) { Hud(e, back); return@AutoTheme }
        val tabs = listOf(Triple(Screen.Dash, Ic.gauge, "Tablero"), Triple(Screen.Diag, Ic.engine, "Diagnóstico"), Triple(Screen.Car, Ic.car, "Auto"), Triple(Screen.Trips, Ic.route, "Sesiones"), Triple(Screen.More, Ic.more, "Más"))
        Scaffold(snackbarHost = { SnackbarHost(snack) { d -> Snackbar(d, containerColor = LocalLook.current.high, contentColor = LocalLook.current.ink) } }, contentWindowInsets = WindowInsets.safeDrawing, bottomBar = {
            if (tabs.any { it.first == now }) NavigationBar(containerColor = LocalLook.current.panel) { tabs.forEach { (x, i, t) -> NavigationBarItem(now == x, { stack = if (x == Screen.Dash) listOf(x) else listOf(Screen.Dash, x) }, { Icon(i, null) }, label = { Text(t, maxLines = 1, softWrap = false) },
                colors = NavigationBarItemDefaults.colors(selectedIconColor = LocalLook.current.needle, selectedTextColor = LocalLook.current.ink, indicatorColor = LocalLook.current.needle.copy(alpha = .16f), unselectedIconColor = LocalLook.current.soft, unselectedTextColor = LocalLook.current.soft)) } }
        }) { pad ->
            // Entrada breve al cambiar de pantalla. Si el teléfono tiene las animaciones apagadas, es instantánea.
            val enter = remember(now) { Animatable(0f) }; LaunchedEffect(now) { enter.animateTo(1f, tween(200)) }; val deep = stack.size > 1 && tabs.none { it.first == now }
            Column(Modifier.padding(pad).consumeWindowInsets(pad).fillMaxSize().graphicsLayer { alpha = enter.value; if (deep) translationX = (1 - enter.value) * 28.dp.toPx() }) {
            alert?.let { a -> LaunchedEffect(a.id) { delay(12000); e.alert.value = null }
                Text(a.text, Modifier.fillMaxWidth().background(LocalLook.current.bad).clickable(onClickLabel = "Cerrar alerta") { e.alert.value = null }.padding(20.dp, 14.dp), color = LocalLook.current.bg, style = MaterialTheme.typography.titleMedium) }
            when (now) {
                Screen.Dash -> Dash(e, go); Screen.Diag -> DiagScreen(e, go, say); Screen.Car -> CarScreen(e, go, say); Screen.Trips -> TripsScreen(e, go); Screen.More -> MoreScreen(e, go)
                Screen.Connect -> Connect(e, back); Screen.Tiles -> TilePicker(e, false, back); Screen.Graphs -> TilePicker(e, true, back); Screen.Tests -> TestsScreen(e, back, say); Screen.Compare -> CompareScreen(e, back, say); Screen.Adapter -> AdapterScreen(e, back, say); is Screen.Session -> SessionScreen(now.trip, back); Screen.Codes -> Codes(e, back); Screen.EditCar -> EditCar(e, back, say); Screen.Catalog -> CatalogScreen(e, back, say); Screen.Accel -> Accel(e, back)
                Screen.Themes -> Themes(e, back); Screen.Alerts -> Alerts(e, back); Screen.Console -> Console(e, back); Screen.About -> About(back); is Screen.Chart -> Chart(e, now.id, back); Screen.Hud -> {}
            } } }
    }
}
