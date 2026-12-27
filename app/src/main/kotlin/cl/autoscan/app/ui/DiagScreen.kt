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

@Composable fun CodeItem(code: String, tag: String?, carName: String?) {
    val i = remember(code) { DtcCatalog.info(code) }; var open by rememberSaveable(code) { mutableStateOf(false) }; val k = LocalLook.current; val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(k.panel).clickable(onClickLabel = if (open) "Cerrar detalle" else "Ver detalle") { open = !open }.animateContentSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(i.code, style = digits(30, 600), color = sevColor(i.severity)); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) { if (tag != null) Text(tag, style = MaterialTheme.typography.labelMedium, color = k.soft); Text("Gravedad: ${i.severity.label.lowercase()}", style = MaterialTheme.typography.labelMedium, color = k.soft) }
            Icon(Ic.down, null, Modifier.rotate(if (open) 180f else 0f), tint = k.soft)
        }
        Text(i.title, style = MaterialTheme.typography.titleMedium)
        if (open) {
            Spacer(Modifier.height(10.dp)); Text(i.severity.advice, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(10.dp)); Text("Sistema", style = MaterialTheme.typography.titleSmall); Soft(i.system)
            if (i.causes.isNotEmpty()) { Spacer(Modifier.height(10.dp)); Text("Causas probables", style = MaterialTheme.typography.titleSmall); i.causes.forEach { Soft("•  $it") } }
            Spacer(Modifier.height(10.dp)); Text("Qué revisar primero", style = MaterialTheme.typography.titleSmall); Soft(i.firstCheck)
            TextButton({ runCatching { ctx.startActivity(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, "$code ${carName.orEmpty()}")) } }, contentPadding = PaddingValues(0.dp)) { Text("Buscar este código en internet") }
        }
    }
}
@Composable fun DiagScreen(e: Engine, go: (Screen) -> Unit, say: (String) -> Unit) {
    val l by e.link.collectAsState(); val d by e.diag.collectAsState(); val car by e.car.collectAsState(); val k = LocalLook.current; val ctx = LocalContext.current; val sc = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }; var ask by remember { mutableStateOf(false) }; val on = l is Link.On
    fun job(t: String, f: suspend () -> Unit) { if (busy == null) sc.launch { busy = t; try { f() } catch (x: CancellationException) { throw x } catch (x: Exception) { say(x.message ?: "No se pudo completar la consulta.") } finally { busy = null } } }
    LaunchedEffect(Unit) { e.watched = emptySet() }
    Page("Diagnóstico", actions = { if (d != null) IconButton({ job("Creando informe") { val f = withContext(Dispatchers.IO) { Report(car, d!!, ResourcesCompat.getFont(ctx, R.font.saira) ?: Typeface.DEFAULT).save(ctx) }; Share.file(ctx, f, "application/pdf") } }) { Icon(Ic.share, "Compartir informe PDF") } }) {
        val x = d
        if (x?.demo == true) Text("DEMO: fallas simuladas", color = k.warn, style = MaterialTheme.typography.labelLarge)
        if (x == null) { Text("Busca fallas guardadas en la computadora del auto", style = MaterialTheme.typography.titleLarge); Soft("Con el contacto puesto. El motor puede estar encendido o apagado.") }
        else {
            val n = x.report.confirmed?.size
            Text(when { n == null -> "El auto no respondió la lectura"; n == 0 && x.report.incomplete -> "Lectura incompleta"; n == 0 && x.report.pending.isNullOrEmpty() && x.report.permanent.isNullOrEmpty() -> "No hay fallas guardadas"; n == 0 -> "Sin fallas confirmadas"; n == 1 -> "1 falla confirmada"; else -> "$n fallas confirmadas" },
                style = MaterialTheme.typography.headlineLarge, color = if (n == 0 && !x.report.incomplete) k.ok else k.ink)
            Soft("Leído el ${date(x.at)}")
            if (x.report.incomplete) Text("El adaptador perdió parte de la respuesta: podrían faltar códigos. Vuelve a escanear.", color = k.warn)
        }
        Main(busy ?: if (!on) "Conectar el auto" else if (x == null) "Escanear el auto" else "Escanear otra vez", Modifier.fillMaxWidth(), Ic.engine, busy == null) { if (on) job("Leyendo códigos…") { e.scan() } else go(Screen.Connect) }
        if (busy != null) LinearProgressIndicator(Modifier.fillMaxWidth())
        x?.let {
            val r = x.report
            r.confirmed.orEmpty().forEach { c -> CodeItem(c, if (c in r.permanent.orEmpty()) "Confirmada y permanente" else "Confirmada", car?.title) }
            r.pending.orEmpty().filter { it !in r.confirmed.orEmpty() }.forEach { CodeItem(it, "Pendiente: detectada, aún sin confirmar", car?.title) }
            r.permanent.orEmpty().filter { it !in r.confirmed.orEmpty() && it !in r.pending.orEmpty() }.forEach { CodeItem(it, "Permanente: se borra sola al repararla", car?.title) }
            if (r.all.isNotEmpty()) Second("Borrar códigos", Modifier.fillMaxWidth(), Ic.trash, on && busy == null, k.bad) { ask = true }
            (e.simulator)?.takeIf { l is Link.On }?.let { sim -> var run by remember { mutableStateOf(sim.engineOn) }
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Motor simulado encendido", Modifier.weight(1f)); Switch(run, { run = it; sim.engineOn = it }) } }
            x.frame?.let { f -> Heading("Datos al momento de la falla"); Panel { Soft("Lo que medía el auto cuando apareció ${f.code}."); f.values.forEach { (p, v) -> Kv(p.name, "${fmt(v, p.decimals)} ${p.unit}") } } }
            x.ready?.let { q -> Heading("Pruebas de emisiones")
                val left = q.monitors.count { !it.complete }
                Panel { Text(if (left == 0) "Todas las pruebas están completas" else if (left == 1) "Falta completar 1 prueba" else "Faltan $left pruebas por completar", style = MaterialTheme.typography.titleMedium)
                    Soft(if (left == 0 && !q.mil) "Buena señal antes de la revisión técnica." else "Se completan solas al manejar unos días. Conviene esperar antes de la revisión técnica."); Spacer(Modifier.height(6.dp))
                    Kv("Luz de falla", if (q.mil) "Encendida" else "Apagada"); q.monitors.forEach { Kv(it.name, if (it.complete) "Completa" else "Incompleta") } } }
        }
        Second("Buscar un código", Modifier.fillMaxWidth(), Ic.search) { go(Screen.Codes) }
    }
    if (ask) Ask("¿Borrar los códigos?", "Apaga el motor y deja el contacto puesto. Se guardará una copia en el historial.\n\nTambién se borran los datos de la falla y se reinician las pruebas de emisiones. Si el problema sigue, el código volverá.", "Borrar códigos", true, { ask = false }) {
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
