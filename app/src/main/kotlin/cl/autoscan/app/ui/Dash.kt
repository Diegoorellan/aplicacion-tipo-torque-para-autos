package cl.autoscan.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cl.autoscan.app.*
import cl.autoscan.core.Pids

fun available(id: Int, s: Set<Int>) = id >= Pids.VOLT || id in s

@Composable fun LinkBar(e: Engine, onOpen: () -> Unit) {
    val k = LocalLook.current; val l by e.link.collectAsState(); val car by e.car.collectAsState()
    val (t, c) = when (val x = l) { Link.Off -> "Sin conexión. Toca para conectar" to k.soft; is Link.Connecting -> x.step to k.warn; is Link.On -> (if (x.demo) "DEMO: datos simulados" else "Conectado") to (if (x.demo) k.warn else k.ok)
        is Link.Retrying -> "Reconectando, intento ${x.n} de 5" to k.warn; is Link.Failed -> "No conectó. Toca para ver por qué" to k.bad }
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Abrir conexión", onClick = onOpen).padding(20.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(car?.title ?: "AutoScan Pro", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(t, style = MaterialTheme.typography.bodySmall, color = c, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        if (l is Link.Connecting || l is Link.Retrying) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp) else Icon(Ic.link, null, tint = c)
    }
}

@Composable fun Dash(e: Engine, go: (Screen) -> Unit) {
    val s by e.settings.collectAsState(); val v by e.values.collectAsState(); val l by e.link.collectAsState(); val trip by e.trip.collectAsState()
    val k = LocalLook.current; val on = l is Link.On
    LaunchedEffect(s.tiles) { e.watched = s.tiles.toSet() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight
        val dial: @Composable (Modifier) -> Unit = { m -> Tacho(v[0x0C], v[0x0D], s.rpm, m) }
        val rest: @Composable (Modifier) -> Unit = { m -> Column(m, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (l == Link.Off || l is Link.Failed) Main("Conectar el auto", Modifier.fillMaxWidth(), Ic.link) { go(Screen.Connect) }
            s.tiles.chunked(2).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                r.forEach { id -> Pids[id]?.let { p -> Tile(p, v[id], remember(v) { e.history(id).takeLast(80) }, Modifier.weight(1f), warn = id == 0x05 && (v[id] ?: 0.0) >= s.coolant) { go(Screen.Chart(id)) } } }
                if (r.size == 1) Spacer(Modifier.weight(1f)) } }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Second(if (trip == null) "Grabar viaje" else "Detener viaje", Modifier.weight(1f), if (trip == null) Ic.play else Ic.route, on, if (trip == null) k.ink else k.bad) { if (trip == null) e.startTrip() else e.stopTrip() }
                Second("Parabrisas", Modifier.weight(1f), Ic.hud) { go(Screen.Hud) }
            }
            TextButton({ go(Screen.Tiles) }, Modifier.align(Alignment.CenterHorizontally)) { Text("Elegir mediciones") }
        } }
        if (wide) Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) { dial(Modifier.fillMaxHeight()) }
            Column(Modifier.weight(1f)) { LinkBar(e) { go(Screen.Connect) }; rest(Modifier.verticalScroll(rememberScrollState())) }
        } else Column { LinkBar(e) { go(Screen.Connect) }; Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            dial(Modifier.widthIn(max = 460.dp).fillMaxWidth()); rest(Modifier.offset(y = (-14).dp)) } }
    }
}

@Composable fun Chart(e: Engine, id: Int, back: () -> Unit) {
    val p = Pids[id] ?: return; val v by e.values.collectAsState(); val k = LocalLook.current; val old = remember { e.watched }
    DisposableEffect(id) { e.watched = setOf(id); onDispose { e.watched = old } }
    val h = remember(v) { e.history(id) }
    Page(p.name, back) {
        Row(verticalAlignment = Alignment.Bottom) { Text(v[id]?.let { fmt(it, p.decimals) } ?: "–", style = digits(76)); Text(" " + p.unit, Modifier.padding(bottom = 12.dp), color = k.soft) }
        if (h.size < 2) Soft("El gráfico aparece cuando el auto informa este dato.")
        else {
            Panel { Spark(h, k.needle, Modifier.fillMaxWidth().height(230.dp), fill = true); Spacer(Modifier.height(8.dp)); Soft("Últimas ${h.size} lecturas") }
            Panel { Kv("Mínimo", "${fmt(h.min().toDouble(), p.decimals)} ${p.unit}"); Kv("Promedio", "${fmt(h.average(), p.decimals)} ${p.unit}"); Kv("Máximo", "${fmt(h.max().toDouble(), p.decimals)} ${p.unit}") }
        }
        if (id > Pids.VOLT) Soft("Valor estimado a partir del aire que entra al motor. Sirve para comparar, no como medición exacta.")
    }
}

@Composable fun TilePicker(e: Engine, back: () -> Unit) {
    val s by e.settings.collectAsState(); val sup by e.supported.collectAsState(); val v by e.values.collectAsState(); val k = LocalLook.current
    val list = Pids.all.filter { sup.isEmpty() || available(it.id, sup) }
    val old = remember { e.watched }
    DisposableEffect(sup) { e.watched = sup; onDispose { e.watched = old } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 6.dp).heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) { IconButton(back) { Icon(Ic.back, "Volver") }; Text("Mediciones", style = MaterialTheme.typography.headlineMedium) }
        Soft(if (sup.isEmpty()) "Conecta el auto para ver solo las que informa." else "Tu auto informa ${sup.count { Pids[it] != null }} mediciones. Las marcadas aparecen en el tablero.", Modifier.padding(horizontal = 20.dp))
        LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp)) { items(list, key = { it.id }) { p ->
            val sel = p.id in s.tiles
            Row(Modifier.fillMaxWidth().toggleable(sel) { e.set { x -> x.copy(tiles = if (sel) x.tiles - p.id else x.tiles + p.id) } }.padding(20.dp, 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(p.name, Modifier.weight(1f)); Text(v[p.id]?.let { fmt(it, p.decimals) + " " + p.unit } ?: "", style = digits(18), color = k.soft); Spacer(Modifier.width(12.dp)); Checkbox(sel, null)
            } } }
    }
}

@Composable fun Hud(e: Engine, back: () -> Unit) {
    val v by e.values.collectAsState(); val s by e.settings.collectAsState(); val k = LOOKS[3]; var mirror by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { e.watched = emptySet() }
    val rpm = (v[0x0C] ?: 0.0).toFloat()
    BoxWithConstraints(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black).clickable(onClickLabel = "Invertir imagen") { mirror = !mirror }) {
        val big = (maxHeight.value * .46f).coerceAtMost(210f).toInt()
        Column(Modifier.fillMaxSize().graphicsLayer { scaleY = if (mirror) -1f else 1f }.padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Big(v[0x0D]?.let { fmt(it, 0) } ?: "–", big, androidx.compose.ui.graphics.Color.White, 600)
            Text("km/h", style = MaterialTheme.typography.headlineSmall, color = k.soft)
            Spacer(Modifier.height(16.dp))
            LinearProgressIndicator({ (rpm / s.rpm).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(14.dp), color = if (rpm >= s.rpm) k.bad else k.needle, trackColor = k.high)
            Spacer(Modifier.height(14.dp)); Text("${fmt(rpm.toDouble(), 0)} rpm     ${v[0x05]?.let { fmt(it, 0) } ?: "–"} °C", style = digits(30), color = k.ink)
        }
        IconButton(back, Modifier.align(Alignment.TopStart).safeDrawingPadding()) { Icon(Ic.back, "Salir", tint = k.soft) }
        Text(if (mirror) "Pon el teléfono bajo el parabrisas. Toca para invertir." else "Toca para reflejar en el parabrisas.", Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(12.dp), color = k.soft, style = MaterialTheme.typography.bodySmall)
    }
}
