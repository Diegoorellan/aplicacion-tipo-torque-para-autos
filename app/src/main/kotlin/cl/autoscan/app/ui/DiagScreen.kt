package cl.autoscan.app.ui

import android.app.SearchManager
import android.content.Intent
import android.graphics.Typeface
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import cl.autoscan.app.*
import cl.autoscan.app.R
import cl.autoscan.core.*
import kotlinx.coroutines.*

@Composable fun sevColor(s: Severity) = LocalLook.current.let { when (s) { Severity.ALTA -> it.bad; Severity.MEDIA -> it.warn; Severity.BAJA -> it.ok; Severity.DESCONOCIDA -> it.soft } }

@Composable fun CodeItem(code: String, tag: String?, carName: String?, part: ModuleCode? = null) {
    val i = remember(code) { DtcCatalog.info(code) }; var open by rememberSaveable(code) { mutableStateOf(false) }; val k = LocalLook.current; val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth().background(k.panel).clickable(onClickLabel = if (open) "Cerrar detalle" else "Ver detalle") { open = !open }.animateContentSize().padding(16.dp, 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(part?.full ?: i.code, Modifier.widthIn(min = 76.dp), style = digits(22, 600), color = sevColor(i.severity)); Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) { Text(i.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(500)))
                Text(listOfNotNull(tag, part?.failureText, "Gravedad ${i.severity.label.lowercase()}").joinToString(". "), style = MaterialTheme.typography.labelSmall, color = k.soft) }
            Icon(Ic.down, null, Modifier.size(20.dp).rotate(if (open) 180f else 0f), tint = k.soft)
        }
        if (open) {
            Spacer(Modifier.height(8.dp)); Text(i.severity.advice, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp)); Text("Sistema", style = MaterialTheme.typography.titleSmall); Soft(i.system)
            if (i.causes.isNotEmpty()) { Spacer(Modifier.height(8.dp)); Text("Causas probables", style = MaterialTheme.typography.titleSmall); i.causes.forEach { Soft("•  $it") } }
            Spacer(Modifier.height(8.dp)); Text("Qué revisar primero", style = MaterialTheme.typography.titleSmall); Soft(i.firstCheck)
            TextButton({ runCatching { ctx.startActivity(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, "${part?.full ?: code} ${carName.orEmpty()}")) } }, contentPadding = PaddingValues(0.dp)) { Text("Buscar este código en internet") }
        }
    }
    HorizontalDivider(color = k.line.copy(alpha = .7f))
}
/** El título dice qué se revisó: "sin fallas" a secas haría creer que se revisó todo el auto. */
fun clean(m: FullScan?): String { val n = m?.modules?.count { it.state == ModuleState.CLEAN } ?: 0; return if (n == 0) "Motor sin fallas" else "Sin fallas en ${n + 1} sistemas" }
fun unread(m: FullScan?) = listOf("Airbag", "Frenos ABS / estabilidad").filter { s -> m?.modules?.none { it.module.name == s } != false }
fun faults(n: Int) = if (n == 1) "1 falla" else "$n fallas"

@Composable private fun System(name: String, status: String, alert: Boolean, detail: String, codes: Int, startOpen: Boolean = false, content: @Composable () -> Unit) {
    val k = LocalLook.current; var open by rememberSaveable(name) { mutableStateOf(startOpen) }
    Line(if (codes > 0) ({ open = !open }) else null) {
        Column(Modifier.weight(1f)) { Text(name, style = MaterialTheme.typography.titleSmall); if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.labelSmall, color = k.soft) }
        Text(status, style = MaterialTheme.typography.labelLarge, color = if (alert) k.bad else k.soft); if (codes > 0) Icon(Ic.down, if (open) "Ocultar fallas" else "Ver fallas", Modifier.size(20.dp).rotate(if (open) 180f else 0f), tint = k.soft)
    }
    if (open && codes > 0) content()
}

@Composable fun DiagScreen(e: Engine, go: (Screen) -> Unit, say: (String) -> Unit) {
    val l by e.link.collectAsState(); val d by e.diag.collectAsState(); val car by e.car.collectAsState(); val k = LocalLook.current; val ctx = LocalContext.current; val sc = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }; var ask by remember { mutableStateOf(false) }; val on = l is Link.On; val step by e.step.collectAsState(); val tests by e.tests.collectAsState()
    fun job(t: String, f: suspend () -> Unit) { if (busy == null) sc.launch { busy = t; try { f() } catch (x: CancellationException) { throw x } catch (x: Exception) { say(x.message ?: "No se pudo completar la consulta.") } finally { busy = null } } }
    LaunchedEffect(Unit) { e.watched = emptySet() }
    Page("Diagnóstico", actions = { if (d != null) IconButton({ job("Creando informe") { val f = withContext(Dispatchers.IO) { Report(car, d, ResourcesCompat.getFont(ctx, R.font.saira) ?: Typeface.DEFAULT).save(ctx) }; Share.file(ctx, f, "application/pdf") } }) { Icon(Ic.share, "Compartir informe PDF") } }) {
        val x = d
        if (x?.demo == true) Text("DEMO: fallas simuladas", color = k.warn, style = MaterialTheme.typography.labelLarge)
        if (x == null) {
            Verdict(Ic.engine, k.needle, "Revisa tu auto", "Fallas del motor, frenos ABS, airbag, dirección y los demás módulos que respondan. Solo lee: no borra ni cambia nada.")
            Panel { Text("Antes de escanear", style = MaterialTheme.typography.titleMedium); Soft("Detén el auto, apaga el motor y deja el contacto puesto.") }
        } else {
            val n = x.report.confirmed?.size; val more = x.modules?.modules?.filter { it.codes.isNotEmpty() }.orEmpty(); val eng = x.report.all.size
            val title = when { more.isNotEmpty() -> "${faults(eng + more.sumOf { it.codes.size })} en ${more.size + if (eng > 0) 1 else 0} sistemas".replace("en 1 sistemas", "en 1 sistema"); n == null -> "El auto no respondió la lectura"; n == 0 && x.report.incomplete -> "Lectura incompleta"; n == 0 && x.report.pending.isNullOrEmpty() && x.report.permanent.isNullOrEmpty() -> clean(x.modules); n == 0 -> "Sin fallas confirmadas"; n == 1 -> "1 falla confirmada"; else -> "$n fallas confirmadas" }
            val bad = eng > 0 || more.isNotEmpty(); val doubt = n == null || x.report.incomplete; val left = unread(x.modules)
            Verdict(if (bad || doubt) Ic.warn else Ic.check, if (bad) (if (n == 0 && more.isEmpty()) k.warn else k.bad) else if (doubt) k.warn else k.ok, title, "${if (x.modules != null) "Escaneo completo" else "Solo motor"}, ${date(x.at)}",
                if (!bad && !doubt && left.isNotEmpty()) (if (left.size == 2) "El airbag y los frenos ABS no se revisaron." else if (left[0] == "Airbag") "El airbag no se revisó." else "Los frenos ABS no se revisaron.") else "")
            if (x.report.incomplete) Text("El adaptador perdió parte de la respuesta: podrían faltar códigos. Vuelve a escanear.", color = k.warn)
        }
        if ((l as? Link.On)?.demo == false) VinNotice(e, go)
        val run = step
        (e.simulator)?.takeIf { l is Link.On }?.let { sim -> var run by remember { mutableStateOf(sim.engineOn) }
                Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) { Text("Motor simulado encendido", Modifier.weight(1f)); Switch(run, { run = it; sim.engineOn = it }) } }
        if (run != null) Panel { Text("Consultando ${run.name}", style = MaterialTheme.typography.titleSmall); Soft("Paso ${run.i + 1} de ${run.n}. No enciendas el motor."); Spacer(Modifier.height(8.dp)); LinearProgressIndicator({ run.i.toFloat() / run.n }, Modifier.fillMaxWidth()); Spacer(Modifier.height(8.dp)); Second("Detener escaneo", Modifier.fillMaxWidth()) { e.stopScan() } }
        else if (busy != null) { Soft(busy!!); LinearProgressIndicator(Modifier.fillMaxWidth()) }
        else if (!on) Main("Conectar el auto", Modifier.fillMaxWidth(), Ic.link) { go(Screen.Connect) }
        else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Main("Escaneo completo", Modifier.weight(1.3f), Ic.search) { job("Leyendo el motor…") { e.fullScan() } }; Second("Solo motor", Modifier.weight(1f), Ic.engine) { job("Leyendo el motor…") { e.scan() } } }
        x?.let {
            val r = x.report; val full = x.modules
            if (full != null && full.note.isNotEmpty()) Panel { Text(full.note, color = k.warn, style = MaterialTheme.typography.bodyMedium) }
            Table {
                System(ScanRecord.ENGINE, if (r.confirmed == null) "No respondió" else if (r.all.isEmpty()) (if (r.incomplete) "Incompleto" else "Sin fallas") else faults(r.all.size), r.all.isNotEmpty(), if (x.ready == null) "" else if (x.ready.mil) "Luz de falla encendida" else "Luz de falla apagada", r.all.size, true) {
                    r.confirmed.orEmpty().forEach { c -> CodeItem(c, if (c in r.permanent.orEmpty()) "Confirmada y permanente" else "Confirmada", car?.title) }
                    r.pending.orEmpty().filter { it !in r.confirmed.orEmpty() }.forEach { CodeItem(it, "Pendiente, aún sin confirmar", car?.title) }
                    r.permanent.orEmpty().filter { it !in r.confirmed.orEmpty() && it !in r.pending.orEmpty() }.forEach { CodeItem(it, "Permanente: se borra sola al repararla", car?.title) }
                }
                full?.modules?.sortedBy { it.state != ModuleState.CODES }?.forEach { m -> System(m.module.label, when (m.state) { ModuleState.CLEAN -> "Sin fallas"; ModuleState.CODES -> faults(m.codes.size); ModuleState.REFUSED -> "No entregó"; ModuleState.INCOMPLETE -> "Incompleto" }, m.state == ModuleState.CODES, m.note, m.codes.size) {
                    m.codes.forEach { c -> CodeItem(c.code, c.state.label, car?.title, c) } } }
                // Lo que más importa no puede quedar en silencio: sin esto parece que el airbag está bien.
                unread(full).forEach { System(it, "No revisado", false, "Si su luz está encendida, la falla sigue ahí", 0) {} }
            }
            if (full != null && full.tried > 0) Soft((if (full.stopped) "Escaneo detenido. " else "") + "Respondieron ${full.modules.size} de ${full.tried} módulos consultados. Un sistema que no aparece no se pudo revisar: puede que tu auto no lo tenga o que este adaptador no llegue a él." + (if (!full.brandKnown) " Sin la marca del auto no se puede saber el nombre de cada módulo: complétala en la ficha." else if (full.modules.any { !it.module.sure }) " “Probable” indica que el nombre del módulo no está confirmado para tu auto." else ""))
            val bad = tests?.count { it.run && !it.passed }
            Table { Line({ go(Screen.Tests) }) { Text("Autopruebas del motor", Modifier.weight(1f)); Text(if (bad == null) "Leer" else if (bad == 0) "Ninguna fuera de límite" else "$bad fuera de límite", color = if ((bad ?: 0) > 0) k.bad else k.soft, style = MaterialTheme.typography.labelLarge) }
                Line({ go(Screen.Compare) }) { Text("Comparar antes y después", Modifier.weight(1f)); Text("Abrir", color = k.soft, style = MaterialTheme.typography.labelLarge) } }
            if (r.all.isNotEmpty()) Second("Borrar códigos del motor", Modifier.fillMaxWidth(), Ic.trash, on && busy == null, k.bad) { ask = true }
            x.frame?.let { f -> Heading("Datos al momento de la falla"); Panel { Soft("Lo que medía el auto cuando apareció ${f.code}."); f.values.forEach { (p, v) -> Kv(p.name, "${fmt(v, p.decimals)} ${p.unit}") } } }
            x.ready?.let { q -> Heading("Pruebas de emisiones")
                val left = q.monitors.count { !it.complete }
                Panel { Text(if (left == 0) "Todas las pruebas están completas" else if (left == 1) "Falta completar 1 prueba" else "Faltan $left pruebas por completar", style = MaterialTheme.typography.titleMedium)
                    Soft(if (left == 0 && !q.mil) "Buena señal antes de la revisión técnica." else "Se completan solas al manejar unos días. Conviene esperar antes de la revisión técnica."); Spacer(Modifier.height(6.dp))
                    Kv("Luz de falla", if (q.mil) "Encendida" else "Apagada"); q.monitors.forEach { Kv(it.name, if (it.complete) "Completa" else "Incompleta") } } }
        }
        Second("Buscar un código", Modifier.fillMaxWidth(), Ic.search) { go(Screen.Codes) }
    }
    if (ask) Ask("¿Borrar los códigos del motor?", "Los de ABS, airbag y otros módulos no se borran.\n\nApaga el motor y deja el contacto puesto. Se guardará una copia en el historial.\n\nTambién se borran los datos de la falla y se reinician las pruebas de emisiones. Si el problema sigue, el código volverá.", "Borrar códigos", true, { ask = false }) {
        ask = false
        job("Borrando códigos…") { say(when (val r = e.clearCodes()) { ClearResult.Ok -> "Códigos borrados. La copia quedó en el historial del auto."; is ClearResult.Blocked -> r.why; is ClearResult.Failed -> r.why }) }
    }
}

@Composable fun Codes(e: Engine, back: () -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }; val car by e.car.collectAsState()
    val t = q.trim().uppercase(); val exact = Regex("[PCBU][0-3][0-9A-F]{3}").matches(t)
    val r = remember(t) { if (t.length < 3) emptyList() else DtcCatalog.search(q.trim()).take(40) }
    Page("Buscar un código", back) {
        Field("Código o palabra, como P0420 o catalizador", q) { q = it }
        if (exact && r.none { it.code == t }) CodeItem(t, null, car?.title)
        r.forEach { key(it.code) { CodeItem(it.code, null, car?.title) } }
        if (t.length >= 3 && r.isEmpty() && !exact) Soft("No hay códigos con ese texto. Prueba con otra palabra.")
        if (t.length < 3) Soft("La app explica ${DtcCatalog.size} códigos comunes a todas las marcas y funciona sin internet.")
    }
}
