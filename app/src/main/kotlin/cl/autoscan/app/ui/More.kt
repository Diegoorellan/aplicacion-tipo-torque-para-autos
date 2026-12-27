package cl.autoscan.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import cl.autoscan.app.*
import cl.autoscan.app.Target
import cl.autoscan.core.AccelTimer
import kotlinx.coroutines.*

@Composable fun Connect(e: Engine, back: () -> Unit) {
    val l by e.link.collectAsState(); val s by e.settings.collectAsState(); val k = LocalLook.current; val ctx = LocalContext.current
    fun ok() = Build.VERSION.SDK_INT < 31 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    var allowed by remember { mutableStateOf(ok()) }; var tick by remember { mutableIntStateOf(0) }; var host by remember { mutableStateOf(s.host) }; var port by remember { mutableStateOf("${s.port}") }
    val ask = rememberLauncherForActivityResult(RequestMultiplePermissions()) { allowed = ok(); tick++ }
    LifecycleResumeEffect(Unit) { allowed = ok(); tick++; onPauseOrDispose { } }
    val paired = remember(allowed, tick) { if (allowed) runCatching { Links.paired(ctx) }.getOrDefault(emptyList()) else emptyList() }
    var was by remember { mutableStateOf(l is Link.On) }
    LaunchedEffect(l) { if (l is Link.On && !was) { delay(500); back() }; was = l is Link.On }
    Page("Conexión", back) {
        when (val x = l) {
            is Link.On -> Panel { Text(if (x.demo) "Modo demo activo" else "Conectado al auto", style = MaterialTheme.typography.titleLarge, color = if (x.demo) k.warn else k.ok); if (x.limited) Soft("Este adaptador no acepta algunos comandos. La app se adaptó y puede leer más lento."); Spacer(Modifier.height(10.dp)); Second("Desconectar", Modifier.fillMaxWidth()) { e.disconnect() } }
            is Link.Connecting, is Link.Retrying -> Panel { Text(if (x is Link.Connecting) x.step else "Reconectando", style = MaterialTheme.typography.titleLarge); Spacer(Modifier.height(10.dp)); LinearProgressIndicator(Modifier.fillMaxWidth()); Spacer(Modifier.height(10.dp)); Second("Cancelar", Modifier.fillMaxWidth()) { e.disconnect() } }
            is Link.Failed -> Panel { Text("No se pudo conectar", style = MaterialTheme.typography.titleLarge, color = k.bad); Text(x.why); s.target?.let { t -> Spacer(Modifier.height(10.dp)); Main("Reintentar con ${t.label}", Modifier.fillMaxWidth()) { e.connect(t) } } }
            Link.Off -> {}
        }
        Heading("Adaptador Bluetooth")
        Soft("1. Enchúfalo al conector OBD2, normalmente bajo el volante.\n2. Pon el contacto del auto.\n3. Vincúlalo en los ajustes de Bluetooth. El PIN suele ser 1234 o 0000.\n4. Elígelo aquí.")
        if (!allowed) Main("Permitir Bluetooth", Modifier.fillMaxWidth(), Ic.link) { ask.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT) + if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray()) }
        else {
            if (!Links.bluetoothOn(ctx)) Text("El Bluetooth está apagado.", color = k.warn)
            paired.forEach { d -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(k.panel).clickable { e.connect(d) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Ic.link, null, tint = if (Links.looksLikeObd(d.label)) k.needle else k.soft); Spacer(Modifier.width(12.dp)); Text(d.label, Modifier.weight(1f)); if (Links.looksLikeObd(d.label)) Text("Parece OBD2", style = MaterialTheme.typography.labelMedium, color = k.soft) } }
            Second("Abrir ajustes de Bluetooth", Modifier.fillMaxWidth()) { runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)) } }
        }
        Heading("Adaptador WiFi"); Soft("Conecta el teléfono a la red del adaptador y usa estos valores, que sirven para casi todos.")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Field("Dirección", host, Modifier.weight(.62f)) { host = it.trim() }; Field("Puerto", port, Modifier.weight(.38f), true) { port = it } }
        Second("Conectar por WiFi", Modifier.fillMaxWidth(), Ic.wifi, host.isNotBlank() && int(port) in 1..65535) { e.set { it.copy(host = host, port = int(port)) }; e.connect(Target.Wifi(host, int(port))) }
        Heading("Sin adaptador"); Soft("Simula un auto en marcha con fallas para conocer la app."); Second("Probar en modo demo", Modifier.fillMaxWidth(), Ic.play) { e.connect(Target.Demo) }
    }
}

@Composable fun TripsScreen(e: Engine, go: (Screen) -> Unit) {
    val list by e.trips.collectAsState(); val trip by e.trip.collectAsState(); val l by e.link.collectAsState(); val v by e.values.collectAsState(); val k = LocalLook.current; val ctx = LocalContext.current; var del by remember { mutableStateOf<Trip?>(null) }
    fun time(s: Double) = (s / 60).toInt().let { if (it >= 60) "${it / 60} h ${it % 60} min" else if (it > 0) "$it min" else "${s.toInt()} s" }
    LaunchedEffect(Unit) { e.watched = emptySet() }
    Page("Sesiones") {
        val t = trip
        if (t != null) Panel { v.size; Text("Grabando", color = k.bad, style = MaterialTheme.typography.titleMedium); Row(verticalAlignment = Alignment.Bottom) { Text(fmt(t.stats.km, 1), style = digits(64)); Text(" km", Modifier.padding(bottom = 10.dp), color = k.soft) }; Soft("${time(t.stats.seconds)}, promedio ${fmt(t.stats.avgSpeed, 0)} km/h"); Spacer(Modifier.height(10.dp)); Main("Detener grabación", Modifier.fillMaxWidth()) { e.stopTrip() } }
        else Main(if (l is Link.On) "Grabar sesión" else "Conectar el auto", Modifier.fillMaxWidth(), Ic.play) { if (l is Link.On) e.startTrip() else go(Screen.Connect) }
        Second("Medir aceleración", Modifier.fillMaxWidth(), Ic.timer) { go(Screen.Accel) }
        if (list.isEmpty() && t == null) Soft("Cada sesión guarda los sensores del tablero, segundo a segundo, para revisarlos después en gráficos. Sigue grabando con la pantalla apagada.")
        list.forEach { x -> key(x.start) { val sp = remember { TripRecorder.column(x.file, 0x0D).let { c -> if (c.size > 200) c.chunked(c.size / 200) { it.average().toFloat() } else c } }
            Panel { Text(date(x.start), style = MaterialTheme.typography.titleMedium); Soft(x.car + if (x.demo) " (demo)" else ""); Spacer(Modifier.height(8.dp)); Spark(sp, k.needle, Modifier.fillMaxWidth().height(60.dp), true, 0f); Spacer(Modifier.height(6.dp))
                Kv("Distancia y tiempo", "${fmt(x.km, 1)} km en ${time(x.seconds)}"); Kv("Velocidad", "${fmt(x.avg, 0)} de promedio, ${fmt(x.max, 0)} máx. km/h"); x.liters?.let { Kv("Consumo estimado", "${fmt(it, 2)} L" + (x.l100?.let { r -> ", ${fmt(r, 1)} L/100 km" } ?: "")) }
                Row { TextButton({ go(Screen.Session(x)) }) { Text("Ver gráficos") }; TextButton({ Share.file(ctx, x.file, "text/csv") }) { Text("CSV") }; TextButton({ del = x }) { Text("Eliminar", color = k.bad) } } } } }
    }
    del?.let { d -> Ask("¿Eliminar esta sesión?", "Se borra del teléfono y no se puede recuperar.", "Eliminar sesión", true, { del = null }) { e.deleteTrip(d); del = null } }
}

@Composable fun Accel(e: Engine, back: () -> Unit) {
    val a by e.accel.collectAsState(); val v by e.values.collectAsState(); val l by e.link.collectAsState(); val k = LocalLook.current; var goal by remember { mutableIntStateOf(1) }; val goals = listOf(60, 100, 120)
    DisposableEffect(Unit) { onDispose { e.stopTimer() } }
    Page("Aceleración", back) {
        Picks(goals.map { "0 a $it km/h" }, goal) { goal = it; e.stopTimer() }
        val st = a?.first
        Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) { Big(fmt(a?.second ?: 0.0, 1), 130, if (st == AccelTimer.State.DONE) k.ok else k.ink, 600); Spacer(Modifier.height(16.dp)); Soft("segundos"); Spacer(Modifier.height(14.dp))
            Text(when (st) { null -> if (l is Link.On) "Toca Preparar" else "Conecta el auto primero"; AccelTimer.State.STOP_FIRST -> "Detén el auto por completo"; AccelTimer.State.READY -> "Listo. Parte cuando quieras"; AccelTimer.State.RUNNING -> "${fmt(v[0x0D] ?: 0.0, 0)} km/h"; AccelTimer.State.DONE -> "0 a ${goals[goal]} km/h en ${fmt(a!!.second, 1)} segundos" }, style = MaterialTheme.typography.titleLarge) }
        Main(if (st == null || st == AccelTimer.State.DONE) "Preparar" else "Cancelar", Modifier.fillMaxWidth(), Ic.timer, l is Link.On) { if (st == null || st == AccelTimer.State.DONE) e.startTimer(goals[goal].toDouble()) else e.stopTimer() }
        Soft("Resultado estimado: depende de la velocidad que informa el auto y de la rapidez del adaptador. Úsalo solo en un circuito cerrado, con otra persona a cargo del teléfono.")
    }
}

@Composable private fun Item(i: ImageVector, t: String, sub: String, on: () -> Unit) = Row(Modifier.fillMaxWidth().clickable(onClick = on).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Icon(i, null, tint = LocalLook.current.needle); Spacer(Modifier.width(16.dp)); Column { Text(t, style = MaterialTheme.typography.titleMedium); Soft(sub) } }
@Composable fun MoreScreen(e: Engine, go: (Screen) -> Unit) = Page("Más") { val s by e.settings.collectAsState()
    Item(Ic.link, "Conexión", "Bluetooth, WiFi o modo demo") { go(Screen.Connect) }; Item(Ic.gauge, "Probar adaptador", "Qué acepta, qué tan rápido lee y registro técnico") { go(Screen.Adapter) }; Item(Ic.engine, "Autopruebas del motor", "Mediciones y límites del fabricante") { go(Screen.Tests) }; Item(Ic.route, "Antes y después", "Compara dos escaneos") { go(Screen.Compare) }; Item(Ic.hud, "Parabrisas", "Velocidad reflejada en el vidrio") { go(Screen.Hud) }; Item(Ic.timer, "Aceleración", "Cronómetro de 0 a 100 km/h") { go(Screen.Accel) }
    Item(Ic.search, "Buscar un código", "Explicaciones sin internet") { go(Screen.Codes) }; Item(Ic.bell, "Alertas", "Temperatura, batería, revoluciones y velocidad") { go(Screen.Alerts) }; Item(Ic.paint, "Apariencia", LOOKS.first { it.id == s.theme }.name) { go(Screen.Themes) }
    Item(Ic.term, "Consola", "Consultas manuales de solo lectura") { go(Screen.Console) }; Item(Ic.info, "Acerca de", "Alcance, privacidad y licencias") { go(Screen.About) } }

@Composable fun Themes(e: Engine, back: () -> Unit) { val s by e.settings.collectAsState(); Page("Apariencia", back) { LOOKS.forEach { t -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(t.bg).border(if (s.theme == t.id) 2.5.dp else 1.dp, if (s.theme == t.id) t.needle else t.line, RoundedCornerShape(6.dp)).clickable { e.set { it.copy(theme = t.id) } }.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
    Text("88", style = digits(40), color = t.ink); Spacer(Modifier.width(16.dp)); Column(Modifier.weight(1f)) { Text(t.name, color = t.ink, style = MaterialTheme.typography.titleMedium); if (s.theme == t.id) Text("En uso", color = t.soft, style = MaterialTheme.typography.bodySmall) else if (t.light) Text("Para ver bien a pleno sol", color = t.soft, style = MaterialTheme.typography.bodySmall) }; listOf(t.needle, t.ok, t.bad).forEach { Box(Modifier.padding(start = 6.dp).size(18.dp).clip(CircleShape).background(it)) } } } } }

@Composable fun Alerts(e: Engine, back: () -> Unit) { val s by e.settings.collectAsState(); Page("Alertas", back) {
    Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("Avisar", style = MaterialTheme.typography.titleMedium); Soft("Con sonido y vibración mientras está conectado") }; Switch(s.alerts, { o -> e.set { it.copy(alerts = o) } }) }
    @Composable fun lim(t: String, v: Float, r: ClosedFloatingPointRange<Float>, st: Float, show: String, f: (Float) -> Unit) = Panel { Kv(t, show); Slider(v, { f(Math.round(it / st) * st) }, valueRange = r, enabled = s.alerts) }
    lim("Motor caliente", s.coolant.toFloat(), 95f..125f, 1f, "${s.coolant} °C") { x -> e.set { it.copy(coolant = x.toInt()) } }
    lim("Batería baja con motor encendido", s.minVolt.toFloat(), 11.5f..13.8f, .1f, "${fmt(s.minVolt, 1)} V") { x -> e.set { it.copy(minVolt = x.toDouble()) } }
    lim("Zona roja del tacómetro", s.rpm.toFloat(), 3000f..9000f, 250f, "${fmt(s.rpm.toDouble(), 0)} rpm") { x -> e.set { it.copy(rpm = x.toInt()) } }
    lim("Límite de velocidad", s.speed.toFloat(), 0f..160f, 5f, if (s.speed == 0) "Sin aviso" else "${s.speed} km/h") { x -> e.set { it.copy(speed = x.toInt()) } }
    Soft("La zona roja y la temperatura normal cambian según el motor. Confírmalas en el manual.") } }

@Composable fun Console(e: Engine, back: () -> Unit) { val l by e.link.collectAsState(); val sc = rememberCoroutineScope(); var q by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; val log = remember { mutableStateListOf<Pair<String, String>>() }
    fun run(c: String) { if (c.isNotBlank() && !busy) sc.launch { busy = true; val r = try { e.console(c).replace('\r', '\n').lines().filter { it.isNotBlank() }.joinToString("\n") } catch (x: CancellationException) { throw x } catch (x: Exception) { x.message ?: "Sin respuesta" }; log.add(0, c.uppercase() to r); busy = false } }
    Page("Consola", back) { Soft("Acepta consultas de lectura, como 01 0C para las revoluciones. Los comandos que escriben en el auto están bloqueados."); Field("Comando", q) { q = it }; Main("Enviar", Modifier.fillMaxWidth(), Ic.term, l is Link.On && !busy) { run(q) }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("ATI", "ATRV", "ATDP", "0100", "010C", "0902").forEach { c -> AssistChip({ run(c) }, { Text(c) }, enabled = l is Link.On && !busy) } }
        if (l !is Link.On) Soft("Conecta el auto para usarla."); log.forEach { (a, b) -> Panel { Text(a, style = digits(20), color = LocalLook.current.needle); Text(b, style = digits(18)) } } } }

@Composable fun About(back: () -> Unit) = Page("Acerca de", back) {
    Text("AutoScan Pro 2.2", style = MaterialTheme.typography.headlineSmall)
    Heading("Qué hace"); Soft("Lee las fallas del motor y de los demás módulos que respondan, las autopruebas y los sensores en vivo. No programa módulos ni modifica la configuración del auto. Borrar los códigos del motor es lo único que cambia algo.")
    Heading("Límites"); Soft("Qué módulos se pueden leer depende del auto y del adaptador. En muchos Peugeot y Citroën, el ABS y el airbag usan pines del conector que un adaptador común no conecta. Que un módulo no aparezca no significa que esté sano. No reemplaza el equipo de la marca, y las causas de cada falla son orientativas.")
    Heading("Privacidad"); Soft("Todo queda en tu teléfono, sin cuentas ni publicidad. El VIN solo se envía a vPIC si lo autorizas o si descargas la ficha técnica. Si buscas un código en internet, se envían el código y el nombre del auto a tu buscador.")
    Heading("Licencias"); Soft("Tipografía Saira, de Omnibus-Type, con licencia SIL Open Font 1.1. Datos de vehículos: nómina de homologación del 3CV, Subsecretaría de Transportes de Chile (noviembre de 2026), y vPIC, NHTSA. Direcciones de módulos contrastadas con opendbc y arduino-psa-diag.") }
