package cl.autoscan.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cl.autoscan.app.*
import cl.autoscan.core.Pids
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.*

class Lane(val name: String, val unit: String, val decimals: Int, val points: List<Pair<Float, Float>>, val gap: Float = 10f) {
    fun at(t: Float) = points.minByOrNull { abs(it.first - t) }?.takeIf { abs(it.first - t) < gap }?.second
}

/** Un carril por sensor, todos con el mismo eje de tiempo: se comparan sin mezclar escalas. */
@Composable fun Lanes(lanes: List<Lane>, from: Float, to: Float, label: (Float) -> String) {
    val k = LocalLook.current; var cur by remember { mutableStateOf<Float?>(null) }; val span = max(to - from, 1f)
    fun pick(x: Float, w: Int) { cur = from + (x / w).coerceIn(0f, 1f) * span }
    Column(Modifier.fillMaxWidth().clip(Round).background(k.panel).pointerInput(from, to) { detectTapGestures { pick(it.x, size.width) } }.pointerInput(from, to) { detectHorizontalDragGestures { c, _ -> pick(c.position.x, size.width) } }) {
        lanes.forEach { l ->
            val shown = cur?.let { l.at(it) } ?: l.points.lastOrNull()?.second
            val lo = l.points.minOfOrNull { it.second }; val hi = l.points.maxOfOrNull { it.second }
            Row(Modifier.fillMaxWidth().padding(16.dp, 11.dp, 16.dp, 2.dp), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) { Text(l.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (lo == null) "Sin lecturas" else "Mín ${fmt(lo.toDouble(), l.decimals)}   Máx ${fmt(hi!!.toDouble(), l.decimals)}", style = MaterialTheme.typography.labelSmall, color = k.soft) }
                Text(shown?.let { fmt(it.toDouble(), l.decimals) } ?: "–", style = digits(26)); Text(" " + l.unit, Modifier.padding(bottom = 3.dp), style = MaterialTheme.typography.labelMedium, color = k.soft)
            }
            Canvas(Modifier.fillMaxWidth().height(76.dp).semantics { contentDescription = "Gráfico de ${l.name}" }) {
                val x = { t: Float -> (t - from) / span * size.width }
                for (i in 1..3) drawLine(k.line.copy(alpha = .6f), Offset(size.width * i / 4, 0f), Offset(size.width * i / 4, size.height), 1f)
                if (lo != null && hi != null) {
                    val r = max(hi - lo, max(abs(hi) * .02f, .01f)); val y = { v: Float -> size.height - 5 - (v - lo) / r * (size.height - 10) }
                    val p = Path(); var last = -99f
                    // Un corte en las lecturas se muestra como corte, no como una línea recta inventada.
                    l.points.forEach { (t, v) -> if (t - last > l.gap) p.moveTo(x(t), y(v)) else p.lineTo(x(t), y(v)); last = t }
                    drawPath(p, k.needle, style = Stroke(1.6.dp.toPx(), join = StrokeJoin.Round))
                }
                cur?.let { drawLine(k.warn, Offset(x(it), 0f), Offset(x(it), size.height), 1.5.dp.toPx()) }
            }
            HorizontalDivider(color = k.line)
        }
        Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), horizontalArrangement = Arrangement.SpaceBetween) { listOf(from, (from + to) / 2, to).forEach { Text(label(it), style = MaterialTheme.typography.labelSmall, color = k.soft) } }
    }
    if (cur != null) Row(verticalAlignment = Alignment.CenterVertically) { Soft("Valores en ${label(cur!!)}", Modifier.weight(1f)); TextButton({ cur = null }) { Text("Quitar cursor") } }
}

@Composable fun LiveGraphs(e: Engine, go: (Screen) -> Unit) {
    val s by e.settings.collectAsState(); val v by e.values.collectAsState(); val sup by e.supported.collectAsState()
    LaunchedEffect(s.graph) { e.watched = s.graph.toSet() }
    var frozen by remember { mutableStateOf<Pair<Float, List<Lane>>?>(null) }
    val live = remember(v, s.graph) { e.now() to s.graph.filter { sup.isEmpty() || available(it, sup) }.mapNotNull { id -> Pids[id]?.let { p -> Lane(p.name, p.unit, p.decimals, e.samples(id)) } } }
    val (t, lanes) = frozen ?: live
    if (lanes.all { it.points.isEmpty() }) Soft("Los gráficos aparecen cuando el auto entrega datos.")
    else Lanes(lanes.map { l -> Lane(l.name, l.unit, l.decimals, l.points.filter { it.first >= t - 60 }, l.gap) }, t - 60, t) { val d = (t - it).roundToInt(); if (d == 0) (if (frozen == null) "Ahora" else "Pausa") else "$d s antes" }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Second(if (frozen == null) "Pausar" else "Seguir", Modifier.weight(1f), if (frozen == null) null else Ic.play, v.isNotEmpty() || frozen != null) { frozen = if (frozen == null) live else null }
        Second("Elegir sensores", Modifier.weight(1f)) { go(Screen.Graphs) }
    }
}

@Composable fun SessionScreen(t: Trip, back: () -> Unit) {
    val cols by produceState<List<Lane>?>(null) { value = withContext(Dispatchers.IO) { TripRecorder.lanes(t.file) } }
    var pick by remember { mutableStateOf<List<String>?>(null) }
    Page(date(t.start), back) {
        Soft(t.car + if (t.demo) " (demo)" else "")
        val all = cols
        if (all == null) LinearProgressIndicator(Modifier.fillMaxWidth()) else if (all.isEmpty()) Soft("Esta grabación no tiene lecturas.")
        else { val sel = pick ?: all.take(4).map { it.name }
            Soft("Compara hasta 4 sensores. Toca o arrastra sobre el gráfico para ver los valores de ese momento.")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { all.forEach { l -> val on = l.name in sel; FilterChip(on, { pick = if (on) sel - l.name else (sel + l.name).takeLast(4) }, { Text(l.name) }) } }
            val end = all.maxOf { it.points.last().first }
            Lanes(all.filter { it.name in sel }, 0f, end) { "%d:%02d".format(it.toInt() / 60, it.toInt() % 60) } }
    }
}
