package cl.autoscan.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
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
    Column(modifier.clip(RoundedCornerShape(6.dp)).background(k.panel).clickable(onClickLabel = "Ver gráfico", onClick = onClick).padding(14.dp, 11.dp, 14.dp, 10.dp)) {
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
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(LocalLook.current.panel).padding(12.dp), content = content)

@Composable fun Heading(t: String, modifier: Modifier = Modifier) = Text(t, modifier.padding(top = 10.dp, bottom = 2.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
@Composable fun Soft(t: String, modifier: Modifier = Modifier) = Text(t, modifier, style = MaterialTheme.typography.bodyMedium, color = LocalLook.current.soft)
@Composable fun Kv(a: String, b: String) = Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    Text(a, Modifier.weight(.44f), style = MaterialTheme.typography.bodyMedium, color = LocalLook.current.soft)
    Text(b, Modifier.weight(.56f), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(500)))
}
@Composable fun Main(t: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, modifier.heightIn(min = 48.dp), enabled, shape = RoundedCornerShape(6.dp)) { icon?.let { Icon(it, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }; Text(t) }
@Composable fun Second(t: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, color: Color = LocalLook.current.ink, onClick: () -> Unit) =
    OutlinedButton(onClick, modifier.heightIn(min = 48.dp), enabled, shape = RoundedCornerShape(6.dp), border = BorderStroke(1.dp, LocalLook.current.line), colors = ButtonDefaults.outlinedButtonColors(contentColor = color)) {
        icon?.let { Icon(it, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }; Text(t) }

@Composable fun Page(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxWidth().padding(start = if (onBack != null) 6.dp else 20.dp, end = 8.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        onBack?.let { IconButton(it) { Icon(Ic.back, "Volver") } }
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis); actions()
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp, 2.dp, 12.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}
@Composable fun Ask(title: String, text: String, yes: String, danger: Boolean = false, onNo: () -> Unit, onYes: () -> Unit) = AlertDialog(onNo, title = { Text(title) }, text = { Text(text) },
    confirmButton = { TextButton(onYes) { Text(yes, color = if (danger) LocalLook.current.bad else LocalLook.current.needle) } }, dismissButton = { TextButton(onNo) { Text("Cancelar", color = LocalLook.current.ink) } })
@Composable fun Field(label: String, v: String, modifier: Modifier = Modifier, number: Boolean = false, onV: (String) -> Unit) = OutlinedTextField(v, onV, modifier.fillMaxWidth(), label = { Text(label) }, singleLine = label != "Notas",
    shape = RoundedCornerShape(6.dp), keyboardOptions = if (number) androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal) else androidx.compose.foundation.text.KeyboardOptions.Default)
@Composable fun Picks(items: List<String>, sel: Int, onSel: (Int) -> Unit) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    items.forEachIndexed { i, t -> FilterChip(i == sel, { onSel(i) }, { Text(t) }, shape = RoundedCornerShape(6.dp)) } }

/** Tabla compacta: filas separadas por una línea fina. */
@Composable fun Table(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(LocalLook.current.panel), content = content)
@Composable fun Line(onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).heightIn(min = if (onClick != null) 48.dp else 40.dp).padding(12.dp, 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), content = content)
    HorizontalDivider(color = LocalLook.current.line.copy(alpha = .7f))
}

/** Velocidad y revoluciones en cifras, con la escala del motor debajo. */
@Composable fun Head(rpm: Double?, speed: Double?, redline: Int) {
    val k = LocalLook.current; val max = (ceil(redline / 1000.0) + 1).toInt().coerceIn(4, 12); val hot = (rpm ?: 0.0) >= redline; val tm = rememberTextMeasurer()
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(k.panel).padding(12.dp, 10.dp, 12.dp, 6.dp)) {
        Row { listOf(Triple(speed, "km/h", k.ink), Triple(rpm, "rpm", if (hot) k.bad else k.ink)).forEach { (v, u, c) -> Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) { Big(v?.let { fmt(it, 0) } ?: "–", 50, c); Text(" $u", style = MaterialTheme.typography.bodyMedium, color = k.soft) } } }
        Spacer(Modifier.height(8.dp))
        Canvas(Modifier.fillMaxWidth().height(30.dp)) {
            val h = 9.dp.toPx(); val red = size.width * redline / 1000f / max
            drawRect(k.high, size = Size(size.width, h)); drawRect(k.bad.copy(alpha = .45f), Offset(red, 0f), Size(size.width - red, h))
            rpm?.let { drawRect(if (hot) k.bad else k.needle, size = Size((it / 1000 / max).toFloat().coerceIn(0f, 1f) * size.width, h)) }
            for (i in 0..max) { val x = size.width * i / max; val t = tm.measure("$i", digits(14).copy(color = k.soft)); drawText(t, topLeft = Offset((x - t.size.width / 2).coerceIn(0f, size.width - t.size.width), h + 3.dp.toPx())) }
        }
    }
}
