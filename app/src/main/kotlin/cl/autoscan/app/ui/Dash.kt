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
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Abrir conexión", onClick = onOpen).padding(12.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(car?.title ?: "AutoScan Pro", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(t, style = MaterialTheme.typography.bodySmall, color = c, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        if (l is Link.Connecting || l is Link.Retrying) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp) else Icon(Ic.link, null, tint = c)
    }
}

@Composable fun Dash(e: Engine, go: (Screen) -> Unit) {
    val s by e.settings.collectAsState(); val v by e.values.collectAsState(); val l by e.link.collectAsState(); val trip by e.trip.collectAsState(); val sup by e.supported.collectAsState(); val rate by e.rate.collectAsState()
    val k = LocalLook.current; val on = l is Link.On
    LaunchedEffect(s.tiles, s.view) { if (s.view != 1) e.watched = s.tiles.toSet() }
    val tiles = s.tiles.filter { sup.isEmpty() || available(it, sup) }
    val table: @Composable () -> Unit = {
        if (on) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { Text("${tiles.size} sensores, $rate lecturas/s", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = k.soft); Text("Mín / Máx", Modifier.width(76.dp), style = MaterialTheme.typography.labelSmall, color = k.soft); Text("Actual", Modifier.width(96.dp), style = MaterialTheme.typography.labelSmall, color = k.soft, textAlign = androidx.compose.ui.text.style.TextAlign.End) }
        Table { tiles.forEach { id -> Pids[id]?.let { p -> val h = remember(v) { e.history(id) }; val warn = id == 0x05 && (v[id] ?: 0.0) >= s.coolant
            Line({ go(Screen.Chart(id)) }) { Text(p.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(if (h.isEmpty()) "" else "${fmt(h.min().toDouble(), p.decimals)} / ${fmt(h.max().toDouble(), p.decimals)}", Modifier.width(76.dp), style = digits(14), color = k.soft, maxLines = 1)
                Row(Modifier.width(96.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.Bottom) { Text(v[id]?.let { fmt(it, p.decimals) } ?: "–", style = digits(24), color = if (warn) k.bad else k.ink, maxLines = 1); Text(" " + p.unit, Modifier.padding(bottom = 2.dp), style = MaterialTheme.typography.labelSmall, color = k.soft, maxLines = 1) } } } } }
        TextButton({ go(Screen.Tiles) }) { Text("Elegir sensores") }
    }
    val clock: @Composable () -> Unit = { tiles.take(6).chunked(2).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        r.forEach { id -> Pids[id]?.let { p -> Tile(p, v[id], remember(v) { e.history(id).takeLast(80) }, Modifier.weight(1f), warn = id == 0x05 && (v[id] ?: 0.0) >= s.coolant) { go(Screen.Chart(id)) } } }
        if (r.size == 1) Spacer(Modifier.weight(1f)) } } }
    val tabs: @Composable () -> Unit = { SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) { listOf("Datos", "Gráficos", "Reloj").forEachIndexed { i, t -> SegmentedButton(s.view == i, { e.set { it.copy(view = i) } }, SegmentedButtonDefaults.itemShape(i, 3, RoundedCornerShape(6.dp)), icon = {}) { Text(t) } } } }
    val foot: @Composable () -> Unit = { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Second(if (trip == null) "Grabar sesión" else "Detener grabación", Modifier.weight(1f), if (trip == null) Ic.play else Ic.route, on, if (trip == null) k.ink else k.bad) { if (trip == null) e.startTrip() else e.stopTrip() }
        Second("Parabrisas", Modifier.weight(1f), Ic.hud) { go(Screen.Hud) } } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(.8f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { LinkBar(e) { go(Screen.Connect) }; if (s.view == 2) Tacho(v[0x0C], v[0x0D], s.rpm, Modifier.fillMaxWidth()) else { Head(v[0x0C], v[0x0D], s.rpm); foot() } }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { tabs(); when (s.view) { 1 -> LiveGraphs(e, go); 2 -> clock(); else -> table() } }
        } else Column { LinkBar(e) { go(Screen.Connect) }; Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (l == Link.Off || l is Link.Failed) Main("Conectar el auto", Modifier.fillMaxWidth(), Ic.link) { go(Screen.Connect) }
            tabs(); if (s.view == 2) Tacho(v[0x0C], v[0x0D], s.rpm, Modifier.widthIn(max = 420.dp).fillMaxWidth()) else Head(v[0x0C], v[0x0D], s.rpm)
            when (s.view) { 1 -> LiveGraphs(e, go); 2 -> clock(); else -> table() }; foot() } }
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

@Composable fun TilePicker(e: Engine, graph: Boolean = false, back: () -> Unit) {
    val s by e.settings.collectAsState(); val sup by e.supported.collectAsState(); val v by e.values.collectAsState(); val k = LocalLook.current
    val list = Pids.all.filter { sup.isEmpty() || available(it.id, sup) }
    val old = remember { e.watched }
    DisposableEffect(sup) { e.watched = sup; onDispose { e.watched = old } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 6.dp).heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) { IconButton(back) { Icon(Ic.back, "Volver") }; Text(if (graph) "Sensores del gráfico" else "Sensores del tablero", style = MaterialTheme.typography.headlineMedium) }
        Soft(if (sup.isEmpty()) "Conecta el auto para ver solo las que informa." else if (graph) "Elige hasta 4 para compararlos." else "Tu auto informa ${sup.count { Pids[it] != null }} sensores. Mientras menos marques, más rápido se actualizan.", Modifier.padding(horizontal = 20.dp))
        LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp)) { items(list, key = { it.id }) { p ->
            val cur = if (graph) s.graph else s.tiles; val sel = p.id in cur
            Row(Modifier.fillMaxWidth().toggleable(sel) { e.set { x -> val n = if (sel) cur - p.id else if (graph) (cur + p.id).takeLast(4) else cur + p.id; if (graph) x.copy(graph = n) else x.copy(tiles = n) } }.padding(20.dp, 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(p.name, Modifier.weight(1f)); Text(v[p.id]?.let { fmt(it, p.decimals) + " " + p.unit } ?: "", style = digits(18), color = k.soft); Spacer(Modifier.width(12.dp)); Checkbox(sel, null)
            } } }
    }
}

@Composable fun Hud(e: Engine, back: () -> Unit) {
    val v by e.values.collectAsState(); val s by e.settings.collectAsState(); val k = LOOKS.first { it.id == "noche" }; var mirror by remember { mutableStateOf(true) }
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
