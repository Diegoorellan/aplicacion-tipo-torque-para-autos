package cl.autoscan.app.ui

import android.graphics.Typeface
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import cl.autoscan.app.*
import cl.autoscan.app.R
import cl.autoscan.core.*
import kotlinx.coroutines.*
import java.io.File

@Composable fun TestsScreen(e: Engine, back: () -> Unit, say: (String) -> Unit) {
    val t by e.tests.collectAsState(); val l by e.link.collectAsState(); val k = LocalLook.current; val sc = rememberCoroutineScope(); var busy by remember { mutableStateOf(false) }; var tried by remember { mutableStateOf(false) }
    Page("Autopruebas del motor", back) {
        Soft("El motor se examina solo mientras manejas. Aquí ves cuánto midió en cada prueba y los límites que puso el fabricante.")
        Main(if (busy) "Leyendo…" else if (t == null) "Leer autopruebas" else "Leer otra vez", Modifier.fillMaxWidth(), Ic.engine, l is Link.On && !busy) { sc.launch { busy = true; try { e.readTests(); tried = true } catch (x: CancellationException) { throw x } catch (x: Exception) { say(x.message ?: "No se pudo leer.") } finally { busy = false } } }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        val list = t
        if (list == null) { if (l !is Link.On) Soft("Conecta el auto para leerlas.") else if (tried) Soft("Este auto no informa sus autopruebas por OBD2.") }
        else { val bad = list.count { it.run && !it.passed }
            Text(if (bad == 0) "Ninguna prueba fuera de límite" else if (bad == 1) "1 prueba fuera de límite" else "$bad pruebas fuera de límite", style = MaterialTheme.typography.titleLarge, color = if (bad == 0) k.ink else k.bad)
            Table { list.sortedBy { if (it.run && !it.passed) 0 else if (it.run && it.margin < .1) 1 else if (it.run) 2 else 3 }.forEach { x ->
                val (s, c) = when { !x.run -> "Sin realizar" to k.soft; !x.passed -> "Fuera de límite" to k.bad; x.margin < .1 -> "Cerca del límite" to k.warn; else -> "Pasa" to k.ink }
                Line { Column(Modifier.weight(1f)) { Text(x.monitor, style = MaterialTheme.typography.bodyMedium); Text(x.test + if (x.run) "    Límites: ${fmt(x.min, x.decimals)} a ${fmt(x.max, x.decimals)} ${x.unit}" else "", style = MaterialTheme.typography.labelSmall, color = k.soft) }
                    Column(horizontalAlignment = Alignment.End) { if (x.run) Text("${fmt(x.value, x.decimals)} ${x.unit}".trim(), style = digits(20)); Text(s, style = MaterialTheme.typography.labelMedium, color = c) } } } }
            Soft("Son los resultados guardados de la última vez que el auto hizo cada prueba. Se reinician al borrar códigos.") }
    }
}

@Composable fun CompareScreen(e: Engine, back: () -> Unit, say: (String) -> Unit) {
    val car by e.car.collectAsState(); val k = LocalLook.current; val ctx = LocalContext.current; val sc = rememberCoroutineScope()
    val scans = car?.scans.orEmpty().filter { it.action != Engine.INCOMPLETE }
    var a by remember { mutableIntStateOf(1) }; var b by remember { mutableIntStateOf(0) }; var pick by remember { mutableIntStateOf(0) }
    fun name(r: ScanRecord) = "${date(r.date)}, ${r.action.lowercase()}"
    Page("Antes y después", back) {
        if (scans.size < 2) { Soft("Haz un escaneo antes de la reparación y otro después. Aquí verás qué fallas se fueron, cuáles siguen y cuáles son nuevas."); return@Page }
        val before = scans.getOrElse(a) { scans[1] }; val after = scans.getOrElse(b) { scans[0] }
        Table { Line({ pick = 1 }) { Text("Antes", Modifier.width(72.dp), color = k.soft); Text(name(before), Modifier.weight(1f)); Icon(Ic.down, "Elegir escaneo") }; Line({ pick = 2 }) { Text("Después", Modifier.width(72.dp), color = k.soft); Text(name(after), Modifier.weight(1f)); Icon(Ic.down, "Elegir escaneo") } }
        if (before.date >= after.date) { Text("Elige en “Antes” un escaneo más antiguo que el de “Después”.", color = k.warn); }
        else { val c = remember(before, after) { Comparison(before.systems, after.systems) }
            @Composable fun part(t: String, l: List<Pair<String, String>>, none: String, color: androidx.compose.ui.graphics.Color) { Heading("$t: ${l.size}"); if (l.isEmpty()) Soft(none) else Table { l.forEach { (s, x) -> Line { Text(x, Modifier.width(92.dp), style = digits(20), color = color); Column(Modifier.weight(1f)) { Text(DtcCatalog.info(x.substringBefore('-')).title, style = MaterialTheme.typography.bodyMedium); Text(s, style = MaterialTheme.typography.labelSmall, color = k.soft) } } } } }
            part("Ya no aparecen", c.gone, "Ninguna falla desapareció.", k.ink); part("Siguen", c.same, "Ninguna falla se repite.", k.warn); part("Nuevas", c.new, "No hay fallas nuevas.", k.bad)
            if (c.notCompared.isNotEmpty()) Soft("Sin comparar, porque solo se leyeron en uno de los dos escaneos: ${c.notCompared.joinToString(", ")}.")
            Soft("Si se borraron los códigos, una falla puede tardar varios viajes en volver a aparecer.")
            Main("Compartir comparación en PDF", Modifier.fillMaxWidth(), Ic.share) { sc.launch { try { val f = withContext(Dispatchers.IO) { Report(car, null, ResourcesCompat.getFont(ctx, R.font.saira) ?: Typeface.DEFAULT, before to after).save(ctx) }; Share.file(ctx, f, "application/pdf") } catch (x: CancellationException) { throw x } catch (x: Exception) { say("No se pudo crear el PDF.") } } } }
    }
    if (pick != 0) AlertDialog({ pick = 0 }, title = { Text(if (pick == 1) "Escaneo de antes" else "Escaneo de después") }, text = { Column(Modifier.verticalScroll(rememberScrollState())) { scans.forEachIndexed { i, r -> Text(name(r), Modifier.fillMaxWidth().clickable { if (pick == 1) a = i else b = i; pick = 0 }.padding(vertical = 13.dp)) } } }, confirmButton = { TextButton({ pick = 0 }) { Text("Cancelar") } })
}

@Composable fun AdapterScreen(e: Engine, back: () -> Unit, say: (String) -> Unit) {
    val l by e.link.collectAsState(); val a by e.adapter.collectAsState(); val k = LocalLook.current; val ctx = LocalContext.current; val sc = rememberCoroutineScope(); var busy by remember { mutableStateOf(false) }
    Page("Probar adaptador", back) {
        Soft("Comprueba qué acepta tu adaptador y a qué velocidad lee. No modifica nada en el auto.")
        Main(if (busy) "Probando…" else "Probar adaptador", Modifier.fillMaxWidth(), Ic.link, l is Link.On && !busy) { sc.launch { busy = true; try { e.checkAdapter() } catch (x: CancellationException) { throw x } catch (x: Exception) { say(x.message ?: "No se pudo probar.") } finally { busy = false } } }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth()); if (l !is Link.On && a == null) Soft("Conecta el auto para probarlo.")
        a?.let { x -> Table { Line { Text("Se identifica como", Modifier.weight(1f)); Text(x.id) }; Line { Text("Protocolo del auto", Modifier.weight(1f)); Text(x.protocol, Modifier.weight(1.2f), textAlign = androidx.compose.ui.text.style.TextAlign.End) }; Line { Text("Velocidad de lectura", Modifier.weight(1f)); Text(if (x.msPerRead == 0) "Sin medir" else "${x.rate} por segundo") }
                x.checks.forEach { (n, ok) -> Line { Text(n, Modifier.weight(1f)); Text(when (ok) { true -> "Sí"; false -> "No"; null -> "No aplica" }, color = when (ok) { true -> k.ink; false -> k.warn; null -> k.soft }) } } }
            Text(if (x.fullScan == null) "Con el protocolo de este auto solo se puede leer el motor. No es culpa del adaptador." else if (x.msPerRead == 0) "El adaptador responde, pero el auto no entregó datos. Revisa que el contacto esté puesto." else if (x.fullScan == false) "Lee el motor, pero no puede escanear los demás módulos." else if (!x.longReplies) "Puede buscar otros módulos, aunque algunas respuestas llegarán cortadas." else "Acepta todo lo que necesita el escaneo completo.", style = MaterialTheme.typography.titleMedium) }
        Heading("Registro técnico"); Soft("Guarda los últimos comandos y respuestas entre la app y el auto. Sirve para encontrar por qué algo no se lee. El VIN se oculta.")
        Second("Compartir registro técnico", Modifier.fillMaxWidth(), Ic.share) { val t = e.log.text(); if (t.isBlank()) say("Aún no hay registro. Conecta el auto primero.") else sc.launch { val f = withContext(Dispatchers.IO) { File(File(ctx.cacheDir, "share").apply { mkdirs() }, "Registro AutoScan.txt").apply { writeText("AutoScan Pro 2.0.1\n$t\n") } }; runCatching { Share.file(ctx, f, "text/plain") }.onFailure { say("No se pudo compartir.") } } }
    }
}
