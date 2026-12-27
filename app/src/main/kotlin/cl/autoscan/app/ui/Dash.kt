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
import cl.autoscan.app.Target
import cl.autoscan.core.Pids

fun available(id: Int, s: Set<Int>) = id >= Pids.VOLT || id in s

@Composable fun LinkBar(e: Engine, onOpen: () -> Unit) {
    val k = LocalLook.current; val l by e.link.collectAsState(); val car by e.car.collectAsState()
    val (t, c) = when (val x = l) { Link.Off -> "Sin conexión. Toca para conectar" to k.soft; is Link.Connecting -> x.step to k.warn; is Link.On -> (if (x.demo) "DEMO: datos simulados" else "Conectado") to (if (x.demo) k.warn else k.ok)
        is Link.Retrying -> "Reconectando, intento ${x.n} de 5" to k.warn; is Link.Failed -> "No conectó. Toca para ver por qué" to k.bad }
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Abrir conexión", onClick = onOpen).padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(car?.title ?: "AutoScan Pro", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis); Spacer(Modifier.width(10.dp))
        Row(Modifier.clip(androidx.compose.foundation.shape.CircleShape).background(c.copy(alpha = .14f)).padding(12.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(androidx.compose.foundation.shape.CircleShape).background(c)); Spacer(Modifier.width(7.dp)); Text(t, style = MaterialTheme.typography.labelMedium, color = c, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

/** Portada sin conexión: cómo quedó el auto la última vez y un solo botón para partir. */
@Composable fun Home(e: Engine, go: (Screen) -> Unit) {
    val car by e.car.collectAsState(); val s by e.settings.collectAsState(); val l by e.link.collectAsState(); val k = LocalLook.current; val c = car; val x = l; val saved = s.target?.takeIf { it !is Target.Demo }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, 18.dp, 16.dp, 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column { Text(c?.title ?: "AutoScan Pro", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge.copy(fontSize = androidx.compose.ui.unit.TextUnit(34f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(39f, androidx.compose.ui.unit.TextUnitType.Sp)))
            Soft(c?.let { listOf(it.plate, it.engine, if (it.km > 0) "${fmt(it.km.toDouble(), 0)} km" else "").filter { t -> t.isNotBlank() }.joinToString(", ") }.orEmpty().ifBlank { "Diagnóstico y sensores de tu auto" }) }
        Column(Modifier.fillMaxWidth().clip(Round).background(k.panel).padding(18.dp)) {
            val busy = x as? Link.Connecting
            Revs(null, s.rpm, scale = false, sweep = busy != null); Spacer(Modifier.height(18.dp))
            Text(if (busy != null) busy.step else if (x is Link.Failed) "No se pudo conectar" else "Sin conexión", style = MaterialTheme.typography.titleLarge, color = if (x is Link.Failed) k.bad else k.ink)
            Soft(if (busy != null) "Mantén el contacto puesto." else if (x is Link.Failed) x.why else if (saved != null) "Pon el contacto. Se usará ${saved.label}." else "Enchufa el adaptador al conector OBD2 y pon el contacto."); Spacer(Modifier.height(14.dp))
            if (busy != null) Second("Cancelar", Modifier.fillMaxWidth()) { e.disconnect() }
            else { Main("Conectar el auto", Modifier.fillMaxWidth(), Ic.link) { if (saved != null) e.connect(saved) else go(Screen.Connect) }
                if (saved != null) TextButton({ go(Screen.Connect) }, Modifier.fillMaxWidth()) { Text("Usar otro adaptador") } }
        }
        val now = System.currentTimeMillis(); val scan = c?.scans?.firstOrNull { !it.demo }; val due = c?.maintenance?.maxByOrNull { it.used(c.km, now) }
        Table {
            if (c != null) {
                val n = scan?.systems?.values?.sumOf { it.size } ?: 0; val cut = scan?.action == Engine.INCOMPLETE
                Go(Ic.engine, "Último escaneo", scan?.let { date(it.date) } ?: "Aún no hay ninguno", when { scan == null -> ""; n > 0 -> faults(n); cut -> "Incompleto"; scan.systems.size == 1 -> "Motor sin fallas"; else -> "Sin fallas" }, when { scan == null -> k.soft; n > 0 -> k.bad; cut -> k.warn; else -> k.ok }) { go(Screen.Diag) }
                due?.let { m -> val u = m.used(c.km, now); Go(Ic.timer, m.name, "Mantención más próxima", if (u >= 1) "Vencida" else "${(u * 100).toInt()} % usado", if (u >= 1) k.bad else if (u >= .85) k.warn else k.soft) { go(Screen.Car) } }
            }
            Go(Ic.search, "Buscar un código", "Qué significa y qué revisar, sin internet") { go(Screen.Codes) }
            if (x !is Link.Connecting) Go(Ic.play, "Probar en modo demo", "Un auto simulado, sin adaptador") { e.connect(Target.Demo) }
        }
    }
}

@Composable fun Dash(e: Engine, go: (Screen) -> Unit) {
    val s by e.settings.collectAsState(); val v by e.values.collectAsState(); val l by e.link.collectAsState(); val trip by e.trip.collectAsState(); val sup by e.supported.collectAsState(); val rate by e.rate.collectAsState()
    val k = LocalLook.current; val on = l is Link.On
    LaunchedEffect(s.tiles, s.view) { if (s.view != 1) e.watched = s.tiles.toSet() }
    val tiles = s.tiles.filter { sup.isEmpty() || available(it, sup) }
    val table: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text("Sensores", style = MaterialTheme.typography.titleLarge); Text(if (on) "$rate lecturas/s" else "", Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.bodySmall, color = k.soft); TextButton({ go(Screen.Tiles) }) { Text("Elegir sensores") } }
        Table { tiles.forEach { id -> Pids[id]?.let { p -> val h = remember(v) { e.history(id) }; val warn = id == 0x05 && (v[id] ?: 0.0) >= s.coolant
            Line({ go(Screen.Chart(id)) }) {
                Column(Modifier.weight(1f)) { Text(if (p.name.length <= 24) p.name else p.short, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (h.isEmpty()) "Sin lecturas" else "Mín ${fmt(h.min().toDouble(), p.decimals)}   Máx ${fmt(h.max().toDouble(), p.decimals)}", style = MaterialTheme.typography.labelSmall, color = k.soft, maxLines = 1) }
                Spark(h.takeLast(60), if (warn) k.bad else k.needle, Modifier.width(48.dp).height(24.dp))
                Row(Modifier.width(92.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.Bottom) { Text(v[id]?.let { fmt(it, p.decimals) } ?: "–", style = digits(28), color = if (warn) k.bad else k.ink, maxLines = 1); Text(" " + p.unit, Modifier.padding(bottom = 3.dp), style = MaterialTheme.typography.labelSmall, color = k.soft, maxLines = 1) } } } } }
    }
    val clock: @Composable () -> Unit = { tiles.take(6).chunked(2).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        r.forEach { id -> Pids[id]?.let { p -> Tile(p, v[id], remember(v) { e.history(id).takeLast(80) }, Modifier.weight(1f), warn = id == 0x05 && (v[id] ?: 0.0) >= s.coolant) { go(Screen.Chart(id)) } } }
        if (r.size == 1) Spacer(Modifier.weight(1f)) } } }
    val tabs: @Composable () -> Unit = { SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) { listOf("Datos", "Gráficos", "Reloj").forEachIndexed { i, t -> SegmentedButton(s.view == i, { e.set { it.copy(view = i) } }, SegmentedButtonDefaults.itemShape(i, 3, Touch), icon = {}) { Text(t) } } } }
    val foot: @Composable () -> Unit = { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Second(if (trip == null) "Grabar sesión" else "Detener grabación", Modifier.weight(1f), if (trip == null) Ic.play else Ic.route, on, if (trip == null) k.ink else k.bad) { if (trip == null) e.startTrip() else e.stopTrip() }
        Second("Parabrisas", Modifier.weight(1f), Ic.hud) { go(Screen.Hud) } } }
    if (l == Link.Off || l is Link.Failed || l is Link.Connecting) { Home(e, go); return }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(.8f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { LinkBar(e) { go(Screen.Connect) }; if (s.view == 2) Tacho(v[0x0C], v[0x0D], s.rpm, Modifier.fillMaxWidth()) else { Head(v[0x0C], v[0x0D], s.rpm); foot() } }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { tabs(); when (s.view) { 1 -> LiveGraphs(e, go); 2 -> clock(); else -> table() } }
        } else Column { LinkBar(e) { go(Screen.Connect) }; Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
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
