package cl.autoscan.app.ui

import android.content.Context
import android.graphics.*
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.exifinterface.media.ExifInterface
import cl.autoscan.app.*
import cl.autoscan.core.*
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID

private fun savePhoto(c: Context, u: Uri): String {
    val tmp = File(c.cacheDir, "foto.tmp"); c.contentResolver.openInputStream(u)!!.use { i -> tmp.outputStream().use { i.copyTo(it) } }
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(tmp.path, o)
    val b = BitmapFactory.decodeFile(tmp.path, BitmapFactory.Options().apply { inSampleSize = maxOf(1, maxOf(o.outWidth, o.outHeight) / 1600) }) ?: error("La imagen no se pudo leer.")
    val rot = ExifInterface(tmp.path).rotationDegrees
    val r = if (rot == 0) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(rot.toFloat()) }, true)
    val f = File(c.filesDir, "foto-${UUID.randomUUID()}.jpg"); f.outputStream().use { r.compress(Bitmap.CompressFormat.JPEG, 88, it) }; tmp.delete(); return f.path
}

@Composable fun CarScreen(e: Engine, go: (Screen) -> Unit, say: (String) -> Unit, startTab: Int = 0) {
    val car by e.car.collectAsState(); val g by e.garage.collectAsState(); val l by e.link.collectAsState(); val k = LocalLook.current; val ctx = LocalContext.current; val sc = rememberCoroutineScope()
    val demo = (l as? Link.On)?.demo == true; val c = car
    var tab by rememberSaveable { mutableIntStateOf(startTab) }; var menu by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }; var askVin by remember { mutableStateOf(false) }; var del by remember { mutableStateOf(false) }
    fun job(f: suspend () -> Unit) { if (!busy) sc.launch { busy = true; try { f() } catch (x: CancellationException) { throw x } catch (x: java.net.UnknownHostException) { say("Sin internet. Conéctate y vuelve a intentar.") } catch (x: Exception) { say(x.message ?: "No se pudo completar.") } finally { busy = false } } }
    val pick = rememberLauncherForActivityResult(PickVisualMedia()) { u -> if (u != null) job { val old = c?.photo; val p = withContext(Dispatchers.IO) { savePhoto(ctx, u) }; e.editCar { it.copy(photo = p) }; if (!old.isNullOrBlank()) File(old).delete() } }
    LaunchedEffect(Unit) { e.watched = emptySet() }
    Page("Mi garaje", actions = { Box { TextButton({ menu = true }, enabled = !demo) { Text("Cambiar auto") }
        DropdownMenu(menu, { menu = false }) { g.cars.forEach { x -> DropdownMenuItem({ Text(x.title) }, { e.pickCar(x.id); menu = false }) }; DropdownMenuItem({ Text("Agregar auto") }, { e.addCar(); menu = false; go(Screen.EditCar) }, leadingIcon = { Icon(Ic.plus, null) })
            if (g.cars.isNotEmpty()) DropdownMenuItem({ Text("Eliminar este auto", color = k.bad) }, { menu = false; del = true }) } } }) {
        if (c == null) { Text("Agrega tu primer auto", style = MaterialTheme.typography.titleLarge); Soft("Al conectar el adaptador, la app lee el VIN y lo crea sola. También puedes hacerlo a mano."); Main("Agregar auto", Modifier.fillMaxWidth(), Ic.plus) { e.addCar(); go(Screen.EditCar) }; return@Page }
        val img = remember(c.photo) { if (c.photo.isBlank()) null else BitmapFactory.decodeFile(c.photo)?.asImageBitmap() }
        val pm = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable(onClickLabel = "Elegir foto") { pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
        if (img != null) Image(img, "Foto de ${c.title}", pm.height(210.dp), contentScale = ContentScale.Crop)
        else Row(pm.background(k.panel).padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Ic.car, null, Modifier.size(44.dp), tint = k.needle); Spacer(Modifier.width(14.dp)); Text("Agregar una foto del auto", style = MaterialTheme.typography.labelLarge) }
        Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(c.title, style = MaterialTheme.typography.headlineLarge); val sub = listOf(c.plate, c.engine, if (c.km > 0) "${fmt(c.km.toDouble(), 0)} km" else "").filter { it.isNotBlank() }; if (sub.isNotEmpty()) Soft(sub.joinToString(", ")) }
            IconButton({ go(Screen.EditCar) }) { Icon(Ic.edit, "Editar datos") } }
        Picks(listOf("Ficha", "ECU", "Historial", "Mantención"), tab) { tab = it }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        when (tab) {
            0 -> {
                val v = Vin.decode(c.vin); val cat = remember(c.specs) { Catalog.of(c.specs) }; val us = c.specs - Catalog.KEY
                if (!demo) VinNotice(e, go)
                if (cat == null) Second("Buscar en el catálogo", Modifier.fillMaxWidth(), Ic.car) { go(Screen.Catalog) }
                else { cat.groups().forEach { s -> Heading(s.title); Panel { s.rows.forEach { Kv(it.label, it.value) } } }; Soft("Datos de homologación de la Subsecretaría de Transportes. Tu versión puede variar."); TextButton({ go(Screen.Catalog) }) { Text("Elegir otra versión") } }
                if (v == null) { }
                else {
                    if (us.isEmpty()) Second("Descargar ficha por VIN (EE. UU.)", Modifier.fillMaxWidth(), Ic.info, !busy) { askVin = true }
                    us["ErrorText"]?.takeIf { us["ErrorCode"] != "0" && Vpic.groups(us).sumOf { it.rows.size } < 12 }?.let { Text("La base de EE. UU. conoce poco de este auto. Usa el catálogo chileno.", color = k.warn) }
                    if (cat != null && us.isNotEmpty()) Heading("Ficha por VIN, base de EE. UU.")
                    Vpic.groups(us).forEach { s -> Heading(s.title); Panel { s.rows.forEach { Kv(it.label, it.value) } } }
                    Heading("Lo que dice el VIN"); Panel { Kv("VIN", v.vin); v.maker?.let { Kv("Marca", it) }; v.country?.let { Kv("Fabricado en", it) }; v.region?.let { Kv("Región", it) }; v.year?.let { Kv("Año probable", "$it") }; Kv("Planta", v.plant.toString()); Kv("Número de serie", v.serial)
                        if (v.region == "Norteamérica") Kv("Dígito verificador", if (v.checkOk) "Correcto" else "No coincide, revisa el VIN") }
                    if (us.isNotEmpty()) TextButton({ askVin = true }) { Text("Actualizar ficha técnica") }
                }
                val mine = listOf("Color" to c.color, "Neumáticos" to c.tires, "Aceite" to c.oil, "Notas" to c.notes).filter { it.second.isNotBlank() }
                if (mine.isNotEmpty()) { Heading("Mis datos"); Panel { mine.forEach { Kv(it.first, it.second) } } }
            }
            1 -> { Soft("Identificación y versión de software que entrega la computadora del motor."); Main(if (busy) "Leyendo…" else "Leer computadora", Modifier.fillMaxWidth(), Ic.engine, l is Link.On && !busy) { job { e.readEcu() } }
                if (c.ecu.isEmpty()) { if (l !is Link.On) Soft("Conecta el auto para hacer la lectura.") } else Panel { c.ecu.forEach { (a, b) -> Kv(a, b) } } }
            2 -> { if (c.scans.isEmpty()) Soft("Aquí quedará cada escaneo y la copia previa a cada borrado.")
                c.scans.forEach { r -> Panel { Text(r.action, style = MaterialTheme.typography.titleMedium); Soft(date(r.date) + if (r.demo) ", demo" else ""); Spacer(Modifier.height(6.dp))
                    if (r.modules.size > 1) Soft("${r.modules.size} sistemas leídos"); if (r.systems.values.all { it.isEmpty() }) Text("Sin códigos", color = k.soft) else r.systems.forEach { (n, l) -> if (l.isNotEmpty() && r.modules.size > 1) Text(n, style = MaterialTheme.typography.titleSmall); l.forEach { Text("$it  ${DtcCatalog.info(it.substringBefore('-')).title}", style = MaterialTheme.typography.bodyMedium) } }; if (r.frame.isNotBlank()) { Spacer(Modifier.height(6.dp)); Text(r.frame, style = MaterialTheme.typography.bodySmall, color = k.soft) } } } }
            else -> MaintTab(e, c, say)
        }
    }
    if (askVin && c != null) Ask("Descargar ficha técnica", "Se enviará el VIN ${c.vin} a vPIC, la base pública de la agencia de seguridad vial de EE. UU. No se envía ningún otro dato.", "Descargar", onNo = { askVin = false }) { askVin = false; job { e.fetchSpecs(c.vin); say("Ficha técnica guardada.") } }
    if (del && c != null) Ask("¿Eliminar ${c.title}?", "Se borran su ficha, historial y mantenciones. No se puede deshacer.", "Eliminar auto", true, { del = false }) { del = false; e.deleteCar(c.id) }
}

@Composable private fun MaintTab(e: Engine, c: Car, say: (String) -> Unit) {
    val k = LocalLook.current; var edit by remember { mutableStateOf<Maintenance?>(null) }; val now = remember { System.currentTimeMillis() }
    if (c.maintenance.isEmpty()) Soft("Agrega lo que quieras recordar. La app avisa cuando esté por vencer, según fecha y kilometraje.")
    c.maintenance.sortedByDescending { it.used(c.km, now) }.forEach { m -> val u = m.used(c.km, now)
        Panel { Row { Text(m.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium); Text(if (u >= 1) "Vencida" else if (u >= .95) "Por vencer" else "Al día", color = if (u >= 1) k.bad else if (u >= .95) k.warn else k.ok, style = MaterialTheme.typography.labelLarge) }
            Soft(listOfNotNull(if (m.everyKm > 0) "cada ${fmt(m.everyKm.toDouble(), 0)} km" else null, if (m.everyMonths > 0) "cada ${m.everyMonths} meses" else null).joinToString(" o ").replaceFirstChar { it.uppercase() }); Spacer(Modifier.height(8.dp))
            LinearProgressIndicator({ u.toFloat().coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), color = if (u >= 1) k.bad else k.needle, trackColor = k.high)
            Row { TextButton({ e.editCar { x -> x.copy(maintenance = x.maintenance.map { if (it.id == m.id) it.copy(lastKm = c.km, lastDate = System.currentTimeMillis()) else it }) }; say("${m.name}: marcada como hecha hoy.") }) { Text("Marcar como hecha") }; TextButton({ edit = m }) { Text("Editar") } } } }
    fun new(n: String, km: Int, mo: Int) { edit = Maintenance("", n, km, mo, c.km, System.currentTimeMillis()) }
    Main("Agregar mantención", Modifier.fillMaxWidth(), Ic.plus) { new("", 10000, 12) }
    Heading("Sugerencias"); Soft("Intervalos generales. Ajústalos según el manual de tu auto.")
    listOf(Triple("Cambio de aceite y filtro", 10000, 12), Triple("Filtro de aire", 20000, 24), Triple("Líquido de frenos", 40000, 24), Triple("Rotación de neumáticos", 10000, 0), Triple("Revisión técnica", 0, 12)).filter { s -> c.maintenance.none { it.name == s.first } }
        .forEach { (n, a, b) -> Row(Modifier.fillMaxWidth().clickable { new(n, a, b) }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) { Text(n, Modifier.weight(1f)); Icon(Ic.plus, "Agregar $n", tint = k.needle) } }
    edit?.let { m -> var n by remember { mutableStateOf(m.name) }; var a by remember { mutableStateOf("${m.everyKm}") }; var b by remember { mutableStateOf("${m.everyMonths}") }; var lk by remember { mutableStateOf("${m.lastKm}") }
        AlertDialog({ edit = null }, title = { Text(if (m.id.isEmpty()) "Nueva mantención" else "Editar mantención") }, text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { Field("Nombre", n) { n = it }; Field("Cada cuántos km (0 = no aplica)", a, number = true) { a = it }; Field("Cada cuántos meses (0 = no aplica)", b, number = true) { b = it }; Field("Km en que se hizo por última vez", lk, number = true) { lk = it }
            if (m.id.isNotEmpty()) TextButton({ e.editCar { x -> x.copy(maintenance = x.maintenance.filter { it.id != m.id }) }; edit = null }) { Text("Eliminar mantención", color = k.bad) } } },
            confirmButton = { TextButton({ val r = m.copy(id = m.id.ifEmpty { UUID.randomUUID().toString() }, name = n.trim(), everyKm = int(a), everyMonths = int(b), lastKm = int(lk)); e.editCar { x -> x.copy(maintenance = x.maintenance.filter { it.id != r.id } + r) }; edit = null }, enabled = n.isNotBlank() && int(a) + int(b) > 0) { Text("Guardar") } }, dismissButton = { TextButton({ edit = null }) { Text("Cancelar") } }) }
}
fun int(s: String) = s.filter { it.isDigit() }.take(7).toIntOrNull() ?: 0

@Composable fun EditCar(e: Engine, back: () -> Unit, say: (String) -> Unit) {
    val now by e.car.collectAsState(); val c = remember { now ?: Car("") }; var x by remember { mutableStateOf(c) }; var km by remember { mutableStateOf(if (c.km > 0) "${c.km}" else "") }; var mass by remember { mutableStateOf("${c.massKg}") }; var disp by remember { mutableStateOf(if (c.displacementL > 0) "${c.displacementL}".replace('.', ',') else "") }
    val vinOk = x.vin.isBlank() || Vin.isValid(x.vin)
    Page("Datos del auto", back) {
        Field("Nombre", x.name) { x = x.copy(name = it) }
        Field("VIN (17 caracteres)", x.vin) { x = x.copy(vin = Vin.clean(it).take(17)) }
        if (!vinOk) Text(if (x.vin.length < 17) "Faltan ${17 - x.vin.length} caracteres." else "Ese VIN no es válido. Nunca lleva las letras I, O ni Q.", color = LocalLook.current.warn, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Field("Marca", x.make, Modifier.weight(1f)) { x = x.copy(make = it) }; Field("Modelo", x.model, Modifier.weight(1f)) { x = x.copy(model = it) } }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Field("Año", x.year, Modifier.weight(1f), true) { x = x.copy(year = it.take(4)) }; Field("Patente", x.plate, Modifier.weight(1f)) { x = x.copy(plate = it.uppercase()) } }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Field("Kilometraje", km, Modifier.weight(1f), true) { km = it }; Field("Color", x.color, Modifier.weight(1f)) { x = x.copy(color = it) } }
        Field("Motor", x.engine) { x = x.copy(engine = it) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Field("Cilindrada en litros", disp, Modifier.weight(1f), true) { disp = it }; Field("Peso en kg", mass, Modifier.weight(1f), true) { mass = it } }
        Soft("La cilindrada mejora el consumo y la potencia estimados.")
        Row(verticalAlignment = Alignment.CenterVertically) { Text("Motor diésel", Modifier.weight(1f)); Switch(x.diesel, { x = x.copy(diesel = it) }) }
        Field("Medida de neumáticos", x.tires) { x = x.copy(tires = it) }; Field("Aceite recomendado", x.oil) { x = x.copy(oil = it) }; Field("Notas", x.notes) { x = x.copy(notes = it) }
        Main("Guardar datos", Modifier.fillMaxWidth(), enabled = vinOk) { e.editCar { o -> x.copy(id = o.id, photo = o.photo, scans = o.scans, maintenance = o.maintenance, ecu = o.ecu, specs = if (o.vin == x.vin) o.specs else o.specs.filterKeys { it == Catalog.KEY }, km = int(km), massKg = int(mass).takeIf { it > 300 } ?: 1400, displacementL = disp.replace(',', '.').toDoubleOrNull()?.takeIf { it in 0.0..12.0 } ?: 0.0) }; if (x.vin != c.vin) e.identify(); say("Datos guardados."); back() }
    }
}

/** Avisa solo lo que falta para reconocer el auto. Si el VIN bastó, no muestra nada. */
@Composable fun VinNotice(e: Engine, go: (Screen) -> Unit) {
    val car by e.car.collectAsState(); val l by e.link.collectAsState(); val missing by e.vinMissing.collectAsState(); val c = car; val k = LocalLook.current
    if (c == null || c.vin.isBlank()) {
        if (l !is Link.On) { Soft("Conecta el adaptador: la app lee el VIN y reconoce el auto sola."); return }
        if (!missing) { Soft("Leyendo el VIN del auto…"); return }
        Panel { Text("El auto no entregó su VIN", style = MaterialTheme.typography.titleSmall); Soft("Con el motor apagado y el contacto puesto, el escaneo completo lo busca en más módulos. Si no aparece, escríbelo una sola vez: está en el padrón y al pie del parabrisas."); Spacer(Modifier.height(8.dp)); Second("Escribir el VIN", Modifier.fillMaxWidth(), Ic.edit) { go(Screen.EditCar) } }
        return
    }
    if (missing && l is Link.On) Soft("El auto conectado no entregó su VIN. Confirma que sea ${c.title}; si no, cámbialo en Mi garaje.")
    if (Catalog.KEY in c.specs) return
    val g = remember(c.vin, c.specs) { Identify.of(c) }
    if (g != null && g.gearboxes.size > 1 && c.model.equals(g.model, true)) Panel { Text("Reconocido por VIN: ${c.title}", style = MaterialTheme.typography.titleSmall); Soft("El VIN no indica la caja de cambios. Elígela para completar la ficha.", Modifier.padding(bottom = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { g.gearboxes.sortedDescending().forEach { b -> Second(b, Modifier.weight(1f)) { e.chooseGearbox(b) } } } }
    else if (c.make.isBlank()) Text("La app no reconoce la marca de este VIN. Elige el auto en el catálogo.", color = k.warn)
}
