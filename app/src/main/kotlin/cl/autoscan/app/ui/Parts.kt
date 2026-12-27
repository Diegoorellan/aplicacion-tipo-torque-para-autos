package cl.autoscan.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import cl.autoscan.app.*
import cl.autoscan.core.Pid
import kotlin.math.*

/** Cifra grande sin el aire que la tipografía deja arriba y abajo. */
@Composable fun Big(t: String, size: Int, color: Color, w: Int = 500) = Text(t, Modifier.height(with(androidx.compose.ui.platform.LocalDensity.current) { (size * .86f).sp.toDp() }).wrapContentHeight(unbounded = true), style = digits(size, w), color = color, maxLines = 1)

/** Tacómetro con aguja: la pieza central de la app. La velocidad va al centro. */
@Composable fun Tacho(rpm: Double?, speed: Double?, redline: Int, modifier: Modifier = Modifier) {
    val k = LocalLook.current
    val max = (ceil(redline / 1000.0) + 1).toInt().coerceIn(4, 12)
    val a by animateFloatAsState(((rpm ?: 0.0) / 1000).toFloat().coerceIn(0f, max.toFloat()), spring(dampingRatio = .75f, stiffness = 90f), label = "rpm")
    val tm = rememberTextMeasurer()
    val hot = (rpm ?: 0.0) >= redline
    Box(modifier.aspectRatio(1.12f).semantics(true) { contentDescription = if (rpm == null) "Sin datos del motor" else "${rpm.toInt()} revoluciones, ${speed?.toInt() ?: "sin dato de"} kilómetros por hora" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.width * .485f; val c = Offset(size.width / 2, r + 2.dp.toPx())
            val from = 150f; val span = 240f
            fun ang(v: Float) = Math.toRadians((from + span * v / max).toDouble())
            fun at(v: Float, rad: Float) = Offset(c.x + (cos(ang(v)) * rad).toFloat(), c.y + (sin(ang(v)) * rad).toFloat())
            val box = Rect(c, r - 5.dp.toPx())
            drawArc(k.bad, from + span * (redline / 1000f) / max, span * (1 - redline / 1000f / max), false, box.topLeft, box.size, style = Stroke(9.dp.toPx()))
            for (i in 0..max * 10) {
                val v = i / 10f; val big = i % 10 == 0; val mid = i % 5 == 0
                drawLine(if (v * 1000 >= redline) k.bad else if (big) k.ink else k.soft.copy(alpha = if (mid) .9f else .5f), at(v, r), at(v, r - (if (big) 20.dp else if (mid) 14.dp else 9.dp).toPx()), (if (big) 3.dp else 1.5.dp).toPx())
                if (big) { val t = tm.measure("${i / 10}", digits(24).copy(color = if (v * 1000 >= redline) k.bad else k.ink)); val p = at(v, r - 38.dp.toPx()); drawText(t, topLeft = Offset(p.x - t.size.width / 2, p.y - t.size.height / 2)) }
            }
            if (rpm != null) {
                val inner = r * .50f; val tip = at(a, r - 4.dp.toPx())
                val th = ang(a); val nx = (-sin(th)).toFloat(); val ny = cos(th).toFloat(); val b = at(a, inner); val w = 4.dp.toPx()
                drawPath(Path().apply { moveTo(b.x + nx * w, b.y + ny * w); lineTo(tip.x + nx, tip.y + ny); lineTo(tip.x - nx, tip.y - ny); lineTo(b.x - nx * w, b.y - ny * w); close() }, k.needle)
            }
        }
        Column(Modifier.padding(top = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Big(speed?.let { fmt(it, 0) } ?: "–", 96, k.ink)
            Text("km/h", style = MaterialTheme.typography.bodyMedium, color = k.soft)
            Spacer(Modifier.height(26.dp))
            Text(rpm?.let { "${fmt(it, 0)} rpm" } ?: "Sin datos", style = digits(24), color = if (hot) k.bad else k.soft)
        }
    }
}

@Composable fun Spark(data: List<Float>, color: Color, modifier: Modifier, fill: Boolean = false, lo: Float? = null, hi: Float? = null) = Canvas(modifier) {
    if (data.size < 2) return@Canvas
    val mn = lo ?: data.min(); val mx = hi ?: data.max(); val sp = max(mx - mn, max(abs(mx) * .02f, .01f))
    val p = Path()
    data.forEachIndexed { i, v -> val x = size.width * i / (data.size - 1); val y = size.height - 2 - (v - mn) / sp * (size.height - 4); if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }
    if (fill) drawPath(Path().apply { addPath(p); lineTo(size.width, size.height); lineTo(0f, size.height); close() }, color.copy(alpha = .16f))
    drawPath(p, color, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
}

@Composable fun Tile(p: Pid, v: Double?, hist: List<Float>, modifier: Modifier, warn: Boolean = false, onClick: () -> Unit) {
    val k = LocalLook.current
    Column(modifier.clip(Round).background(k.panel).clickable(onClickLabel = "Ver gráfico", onClick = onClick).padding(14.dp, 11.dp, 14.dp, 10.dp)) {
        Text(p.short, style = MaterialTheme.typography.labelMedium, color = k.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(v?.let { fmt(it, p.decimals) } ?: "–", style = digits(36), color = if (warn) k.bad else k.ink, maxLines = 1)
            Text(" " + p.unit, style = MaterialTheme.typography.labelMedium, color = k.soft, modifier = Modifier.padding(bottom = 5.dp), maxLines = 1)
        }
        Spacer(Modifier.height(5.dp))
        Spark(hist, if (warn) k.bad else k.needle, Modifier.fillMaxWidth().height(20.dp))
    }
}

@Composable fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(Round).background(LocalLook.current.panel).padding(16.dp, 14.dp), content = content)

@Composable fun Heading(t: String, modifier: Modifier = Modifier) = Text(t, modifier.padding(top = 14.dp, bottom = 2.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
@Composable fun Soft(t: String, modifier: Modifier = Modifier) = Text(t, modifier, style = MaterialTheme.typography.bodyMedium, color = LocalLook.current.soft)
@Composable fun Kv(a: String, b: String) = Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    Text(a, Modifier.weight(.44f), style = MaterialTheme.typography.bodyMedium, color = LocalLook.current.soft)
    Text(b, Modifier.weight(.56f), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(500)))
}
@Composable fun Main(t: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, modifier.heightIn(min = 52.dp), enabled, shape = Touch) { icon?.let { Icon(it, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }; Text(t) }
@Composable fun Second(t: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, color: Color = LocalLook.current.ink, onClick: () -> Unit) =
    OutlinedButton(onClick, modifier.heightIn(min = 52.dp), enabled, shape = Touch, border = BorderStroke(1.dp, LocalLook.current.line), colors = ButtonDefaults.outlinedButtonColors(contentColor = color)) {
        icon?.let { Icon(it, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }; Text(t) }

@Composable fun Page(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxWidth().padding(start = if (onBack != null) 6.dp else 16.dp, end = 8.dp).heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
        onBack?.let { IconButton(it) { Icon(Ic.back, "Volver") } }
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis); actions()
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, 4.dp, 16.dp, 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}
@Composable fun Ask(title: String, text: String, yes: String, danger: Boolean = false, onNo: () -> Unit, onYes: () -> Unit) = AlertDialog(onNo, title = { Text(title) }, text = { Text(text) },
    confirmButton = { TextButton(onYes) { Text(yes, color = if (danger) LocalLook.current.bad else LocalLook.current.needle) } }, dismissButton = { TextButton(onNo) { Text("Cancelar", color = LocalLook.current.ink) } })
@Composable fun Field(label: String, v: String, modifier: Modifier = Modifier, number: Boolean = false, onV: (String) -> Unit) = OutlinedTextField(v, onV, modifier.fillMaxWidth(), label = { Text(label) }, singleLine = label != "Notas",
    shape = Touch, keyboardOptions = if (number) androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal) else androidx.compose.foundation.text.KeyboardOptions.Default)
@Composable fun Picks(items: List<String>, sel: Int, onSel: (Int) -> Unit) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    items.forEachIndexed { i, t -> FilterChip(i == sel, { onSel(i) }, { Text(t) }, shape = Touch) } }

/** Tabla compacta: filas separadas por una línea fina. La última línea queda recortada. */
@Composable fun Table(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().clip(Round).background(LocalLook.current.panel).layout { m, c -> val p = m.measure(c); layout(p.width, (p.height - 1.dp.roundToPx()).coerceAtLeast(0)) { p.place(0, 0) } }, content = content)
@Composable fun Line(onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).heightIn(min = if (onClick != null) 54.dp else 46.dp).padding(16.dp, 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), content = content)
    HorizontalDivider(Modifier.padding(start = 16.dp), color = LocalLook.current.line.copy(alpha = .7f))
}

/** La pieza propia de la app: un tacómetro de barras que crecen hacia la zona roja. [sweep] imita el barrido de agujas al dar el contacto. */
@Composable fun Revs(rpm: Double?, redline: Int, modifier: Modifier = Modifier, scale: Boolean = true, sweep: Boolean = false) {
    val k = LocalLook.current; val max = (ceil(redline / 1000.0) + 1).toInt().coerceIn(4, 12); val tm = rememberTextMeasurer()
    val a by animateFloatAsState(((rpm ?: 0.0) / 1000 / max).toFloat().coerceIn(0f, 1f), spring(dampingRatio = .9f, stiffness = 200f), label = "rpm")
    val lit = if (sweep) rememberInfiniteTransition(label = "barrido").animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "barrido").value else a
    val hot = (rpm ?: 0.0) >= redline
    Canvas(modifier.fillMaxWidth().height(if (scale) 74.dp else 54.dp)) {
        val n = 48; val foot = if (scale) 20.dp.toPx() else 0f; val h = size.height - foot; val step = size.width / n; val w = step * .56f; val red = redline / 1000f / max
        for (i in 0 until n) {
            val f = (i + .5f) / n; val bh = h * (.3f + .7f * f.pow(1.7f)); val zone = f >= red; val on = f <= lit
            drawRoundRect(when { on -> if (zone || hot) k.bad else k.needle; zone -> k.bad.copy(alpha = .3f); else -> k.high }, Offset(i * step + (step - w) / 2, h - bh), Size(w, bh), CornerRadius(w / 2))
        }
        if (scale) for (i in 0..max) { val x = size.width * i / max; val t = tm.measure("$i", digits(14).copy(color = if (i * 1000 >= redline) k.bad else k.soft)); drawText(t, topLeft = Offset((x - t.size.width / 2).coerceIn(0f, size.width - t.size.width), h + 5.dp.toPx())) }
    }
}

/** Velocidad como cifra principal, revoluciones al lado y su escala debajo. */
@Composable fun Head(rpm: Double?, speed: Double?, redline: Int) {
    val k = LocalLook.current; val hot = (rpm ?: 0.0) >= redline
    Column(Modifier.fillMaxWidth().clip(Round).background(k.panel).padding(18.dp, 18.dp, 18.dp, 12.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Big(speed?.let { fmt(it, 0) } ?: "–", 88, k.ink); Text(" km/h", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = k.soft)
            Big(rpm?.let { fmt(it, 0) } ?: "–", 42, if (hot) k.bad else k.ink); Text(" rpm", style = MaterialTheme.typography.bodyMedium, color = k.soft)
        }
        Spacer(Modifier.height(12.dp)); Revs(rpm, redline)
    }
}

/** Resultado de un vistazo: ícono, título y qué se revisó, sobre un tinte del color de estado. */
@Composable fun Verdict(icon: ImageVector, color: Color, title: String, sub: String, note: String = "") = Row(Modifier.fillMaxWidth().clip(Round).background(color.copy(alpha = .13f).compositeOver(LocalLook.current.panel)).padding(18.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    Box(Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape).background(color), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(27.dp), tint = LocalLook.current.let { if (it.light) Color.White else it.bg }) }
    Column(Modifier.weight(1f)) { Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge); Text(sub, style = MaterialTheme.typography.bodyMedium, color = LocalLook.current.soft); if (note.isNotEmpty()) Text(note, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium) }
}

/** Fila que lleva a otra pantalla. */
@Composable fun Go(icon: ImageVector, title: String, sub: String = "", value: String = "", valueColor: Color = LocalLook.current.soft, onClick: () -> Unit) = Line(onClick) {
    Icon(icon, null, Modifier.padding(end = 4.dp), tint = LocalLook.current.needle)
    Column(Modifier.weight(1f).padding(vertical = 5.dp)) { Text(title, style = MaterialTheme.typography.titleMedium); if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = LocalLook.current.soft) }
    if (value.isNotEmpty()) Text(value, style = MaterialTheme.typography.labelLarge, color = valueColor); Icon(Ic.next, null, Modifier.size(18.dp), tint = LocalLook.current.soft)
}
