package cl.autoscan.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import cl.autoscan.core.*
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class ScreensTest {
    @get:Rule val ui = createComposeRule()
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private var sim: SimulatedCar? = null
    private val e by lazy { Engine(ctx) { _, t, _ -> if (t is Target.Wifi) throw ObdException("El adaptador WiFi no respondió.") else SimulatedCar(latencyMs = 3).also { sim = it }.let { s -> if (t is Target.Bt) object : ObdTransport by s { override val isDemo = false } else s } } }

    @After fun end() { e.disconnect(); File(ctx.filesDir, "garaje.json").delete() }
    private fun until(what: String, ms: Long = 15000, f: () -> Boolean) { val end = System.currentTimeMillis() + ms; while (!f()) { if (System.currentTimeMillis() > end) fail("No ocurrió: $what (link=${e.link.value})"); Thread.sleep(20) } }
    private fun on(t: Target = Target.Demo) { e.connect(t); until("conexión") { e.link.value is Link.On && e.values.value[0x0C] != null } }
    private fun shot(n: String) { ui.onRoot().captureRoboImage("build/shots/$n.png") }

    @Test fun emptyDash() { ui.setContent { Root(e) }; ui.onNodeWithText("Conectar el auto").assertExists(); shot("01-vacio") }
    @Test fun dash() { on(); Thread.sleep(9000); e.startTrip(); ui.setContent { Root(e) }; until("mosaicos") { e.values.value[Pids.VOLT] != null && e.values.value[0x2F] != null }; ui.onNodeWithText("DEMO: datos simulados").assertExists(); shot("02-tablero") }
    @Test @Config(qualifiers = "w892dp-h412dp-land-xxhdpi") fun dashLand() { on(); Thread.sleep(7000); ui.setContent { Root(e) }; shot("03-tablero-horizontal") }
    @Test @Config(qualifiers = "w892dp-h412dp-land-xxhdpi") fun hudLand() { on(); ui.setContent { Root(e, Screen.Hud) }; shot("22-parabrisas-horizontal") }
    @Test fun diagAndClear() {
        on(); runBlocking { e.scan() }; ui.setContent { Root(e, Screen.Diag) }
        ui.onNodeWithText("2 fallas confirmadas").assertExists(); shot("04-diagnostico")
        ui.onNodeWithText("Falla de encendido en el cilindro 1").performClick(); ui.onNodeWithText("Causas probables").assertExists(); shot("05-detalle")
        runBlocking {
            assertTrue(e.clearCodes() is ClearResult.Blocked); assertEquals(2, e.diag.value!!.report.confirmed!!.size)
            sim!!.engineOn = false
            assertEquals(ClearResult.Ok, e.clearCodes()); assertEquals(0, e.diag.value!!.report.confirmed!!.size)
        }
        until("historial") { e.car.value!!.scans.size == 4 }
        assertTrue(e.car.value!!.scans.any { it.action == "Copia antes de borrar" && it.codes.contains("P0301") && it.frame.contains("RPM") })
        assertTrue("el demo no toca el garaje real", e.garage.value.cars.isEmpty())
    }
    @Test fun fullScanAndCompare() {
        on(); ui.setContent { Root(e, Screen.Diag) }; shot("30-diag-inicio")
        val blocked = runBlocking { e.fullScan() }; assertTrue(blocked.modules!!.modules.isEmpty()); ui.waitForIdle(); shot("31-motor-encendido")
        sim!!.engineOn = false; val d = runBlocking { e.fullScan() }; assertEquals(5, d.modules!!.modules.size); assertEquals(6, d.tests!!.size); assertNull(e.step.value)
        ui.waitForIdle(); ui.onNodeWithText("6 fallas en 3 sistemas").assertExists(); ui.onNodeWithText("Frenos ABS / estabilidad").performScrollTo().performClick(); ui.onNodeWithText("C0035-13").assertExists(); shot("32-escaneo-completo")
        val again = d.copy(at = d.at); runBlocking { e.clearCodes() }; runBlocking { e.fullScan() }
        until("lecturas siguen") { e.link.value is Link.On && e.values.value[0x0C] != null }
        val s = e.car.value!!.scans; assertEquals(listOf("P0301", "P0420", "P0171"), again.report.all); val c = Comparison(s.last { it.action == "Escaneo completo" }.systems, s.first().systems)
        assertEquals(setOf("P0301", "P0171"), c.gone.map { it.second }.toSet()); assertTrue("Airbag (probable)" !in s.first().systems)
    }
    @Test fun workshopScreens() {
        on(); sim!!.engineOn = false; runBlocking { e.fullScan(); e.clearCodes(); e.fullScan(); e.checkAdapter(); e.readTests() }; assertTrue("[VIN oculto" in e.log.text())
        e.editCar { it.copy(scans = listOf(it.scans.first(), it.scans.last { x -> x.action == "Escaneo completo" })) }; until("dos escaneos") { e.car.value!!.scans.size == 2 }
        var n by androidx.compose.runtime.mutableIntStateOf(0); val l = listOf(Screen.Tests to "33-autopruebas", Screen.Compare to "34-comparar", Screen.Adapter to "35-adaptador", Screen.Graphs to "36-elegir")
        ui.setContent { androidx.compose.runtime.key(n) { Root(e, l[n].first) } }; l.forEachIndexed { i, x -> n = i; ui.waitForIdle(); shot(x.second) }
    }
    @Test fun stopFullScan() { on(); sim!!.engineOn = false; val j = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch { e.fullScan() }; until("en marcha") { e.step.value != null }; e.stopScan(); until("detenido") { j.isCompleted }; assertTrue(e.diag.value!!.modules!!.stopped); until("sigue") { e.values.value[0x0C] != null } }
    @Test fun graphs() { e.set { it.copy(view = 1) }; on(); Thread.sleep(9000); ui.setContent { Root(e) }; ui.onNodeWithText("Pausar").assertExists(); shot("37-graficos"); e.set { it.copy(view = 2) }; ui.waitForIdle(); shot("38-reloj"); e.set { it.copy(view = 0) } }
    @Test fun session() {
        val r = TripRecorder(File(ctx.filesDir, "x"), "Auto", true, listOf(0x0C, 0x0D, 0x05, 0x0B)); repeat(3) { r.row(mapOf(0x0C to 800.0, 0x0D to 0.0)) }; r.close(); val f = File(ctx.filesDir, "x").listFiles()!!.first { it.name.endsWith(".csv") }
        assertEquals(listOf(800f, 800f, 800f), TripRecorder.column(f, 0x0C)); assertTrue(TripRecorder.column(f, 0x2F).isEmpty()); assertEquals(2, TripRecorder.lanes(f).size)
        val head = f.readLines()[0]; f.writeText(head + "\n" + (0..5000).joinToString("\n") { "$it.0,${if (it == 2500) 6500 else 800 + it % 7},${it % 90},${60 + it / 200},${30 + it % 40}" })
        val l = TripRecorder.lanes(f); assertTrue("no esconde el pico", l[0].points.any { it.second == 6500f } && l[0].points.size < 1500); assertTrue("línea continua", l[2].points.zipWithNext().all { (p, q) -> q.first - p.first <= l[2].gap })
        ui.setContent { Root(e, Screen.Session(Trip(f, System.currentTimeMillis(), "Auto de demostración", true, 1.0, 5000.0, 1.0, 1.0, 1.0, null, null))) }; ui.waitUntil(10000) { ui.onAllNodesWithText("83:20").fetchSemanticsNodes().isNotEmpty() }; shot("39-sesion")
    }
    @Test fun adapterThatHangsStillGivesResults() {
        val c = SimulatedCar(latencyMs = 3, vin = null).apply { engineOn = false }; var asked = 0; var dies = false
        val h = Engine(ctx) { _, _, _ -> object : ObdTransport by c { override val isDemo = false; override fun send(cmd: String, timeoutMs: Long): String { if (cmd == "0A") { asked++; throw ObdTimeout(cmd) }; if (dies && cmd == "ATSH740") throw AdapterStuck(); return c.send(cmd, timeoutMs) } } }
        h.set { it.copy(skipPermanent = false) }; h.connect(Target.Bt("00:11:22:33:44:55", "OBDII")); until("conexión") { h.link.value is Link.On && h.values.value[0x0C] != null }
        ui.setContent { Root(h, Screen.Diag) }; until("sin VIN") { h.vinMissing.value }; ui.waitForIdle(); ui.onNodeWithText("El auto no entregó su VIN").assertExists(); shot("40-sin-vin")
        h.editCar { it.copy(make = "Nissan") }; until("marca") { h.car.value?.make == "Nissan" }
        val d = runBlocking { h.fullScan() }; assertEquals(2, d.report.confirmed!!.size); assertEquals(5, d.modules!!.modules.size); assertNull(d.report.permanent); assertTrue(h.settings.value.skipPermanent)
        runBlocking { h.scan() }; assertEquals(1, asked)
        dies = true; val cut = runBlocking { h.fullScan() }; assertEquals(2, cut.report.confirmed!!.size); assertTrue("se desconectó" in cut.modules!!.note)
        h.set { it.copy(skipPermanent = false) }; h.disconnect()
    }
    private fun withVin(v: String): Engine { val h = Engine(ctx) { _, _, _ -> object : ObdTransport by SimulatedCar(latencyMs = 3, vin = v) { override val isDemo = false } }; h.connect(Target.Bt("00:11:22:33:44:55", "OBDII")); until("vin") { h.garage.value.current?.vin == v }; return h }
    @Test fun engineOnlyResultNeverSoundsLikeTheWholeCar() {
        on(); sim!!.engineOn = true; sim!!.confirmed = emptyList(); sim!!.pending = emptyList(); sim!!.permanent = emptyList(); runBlocking { e.fullScan() }
        ui.setContent { Root(e, Screen.Diag) }; ui.onNodeWithText("Motor sin fallas").assertExists(); ui.onNodeWithText("Airbag").assertExists(); assertEquals(2, ui.onAllNodesWithText("No revisado").fetchSemanticsNodes().size); shot("42-solo-motor")
    }
    @Test fun homeTellsHowTheCarIs() {
        val c = Car("1", vin = "VR7ACYHZSMY000000", plate = "ABCD12", km = 48200).identified(); val now = System.currentTimeMillis()
        val g = Engine(ctx); g.set { it.copy(target = Target.Bt("00:11:22:33:44:55", "OBDII")) }
        g.editCar { c.copy(scans = listOf(ScanRecord(now, listOf("P0420"), "Escaneo completo", "", false)), maintenance = listOf(Maintenance("a", "Aceite y filtro", 10000, 12, 39000, now))) }
        ui.setContent { Root(g) }; ui.onNodeWithText("Citroën C5 Aircross 2021").assertExists(); ui.onNodeWithText("1 falla").assertExists(); ui.onNodeWithText("92 % usado").assertExists(); ui.onNodeWithText("Usar otro adaptador").assertExists(); shot("43-portada")
        g.set { it.copy(theme = "dia") }; ui.waitForIdle(); shot("44-portada-dia"); g.set { it.copy(theme = "grafito", target = null) }
    }
    @Test fun vinNeverLandsOnAnotherMake() {
        val g = Engine(ctx); g.addCar(); g.editCar { it.copy(make = "Citroën", model = "C5 Aircross") }
        val h = withVin("3N1CC1AD0CK000000"); assertEquals(2, h.garage.value.cars.size); assertEquals("", h.garage.value.cars[0].vin); until("tiida") { h.car.value?.title == "Nissan Tiida 2012" }; h.disconnect()
    }
    @Test fun tiidaRecognisedByVin() {
        val h = withVin("3N1CC1AD0CK000000"); until("modelo") { h.car.value?.title == "Nissan Tiida 2012" }; assertFalse(h.askOnline.value)
        ui.setContent { Root(h, Screen.Car) }; ui.onNodeWithText("Reconocido por VIN: Nissan Tiida 2012").assertExists(); shot("41-tiida")
        ui.onNodeWithText("Manual").performClick(); until("ficha") { h.car.value?.specs?.containsKey(Catalog.KEY) == true }; assertEquals("Nissan Tiida 2012", GarageStore(ctx.filesDir).load().current!!.title); h.disconnect()
    }
    @Test fun unknownVinAsksOnceBeforeUsingInternet() {
        val h = withVin("1HGCM82633A004352"); until("pregunta") { h.askOnline.value }; ui.setContent { Root(h, Screen.Diag) }; ui.onNodeWithText("¿Identificar autos por internet?").assertExists()
        h.allowOnline(false); assertFalse(h.askOnline.value); h.identify(); assertFalse("no insiste", h.askOnline.value); assertEquals(false, SettingsStore(ctx).load().vinOnline); h.disconnect()
        ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE).edit().remove("vinnet").commit()
    }
    @Test fun carSheet() {
        val m = Vpic.parse(javaClass.getResource("/vpic.json")!!.readText())
        e.addCar(); e.editCar { it.copy(vin = "3N1AB7AP8HY250000", km = 84200, plate = "AB CD 12").withSpecs(m).copy(maintenance = listOf(Maintenance("1", "Cambio de aceite y filtro", 10000, 12, 73900, System.currentTimeMillis()))) }
        until("auto") { e.car.value?.make == "Nissan" }
        ui.setContent { Root(e, Screen.Car) }; ui.onNodeWithText("Peso en vacío").assertExists(); shot("06-ficha")
        ui.onNodeWithText("Mantención").performClick(); ui.onNodeWithText("Vencida").assertExists(); shot("07-mantencion")
    }
    @Test fun realCarIsSavedByVin() { on(Target.Bt("00:11:22:33:44:55", "OBDII")); until("vin") { e.garage.value.current?.vin == "1HGCM82633A004352" }; runBlocking { e.readEcu() }; assertEquals("Gasolina", e.garage.value.current!!.ecu["Combustible informado"]); assertEquals(1, GarageStore(ctx.filesDir).load().cars.size) }
    @Test fun dieselCitroen() {
        val d = Engine(ctx) { _, _, _ -> object : ObdTransport by SimulatedCar(latencyMs = 3, vin = "VR7ACYHZRML000000", diesel = true) { override val isDemo = false } }
        d.connect(Target.Bt("00:11:22:33:44:55", "OBDII")); until("diésel") { d.car.value?.diesel == true && d.values.value[0x10] != null }
        until("reconocido por VIN") { d.car.value?.title?.startsWith("Citroën C5 Aircross") == true }; until("sin estimación falsa") { Pids.L100 !in d.values.value && Pids.KW !in d.values.value }; d.disconnect()
    }
    @Test fun catalog() {
        e.addCar(); e.editCar { it.copy(make = "Citroën", model = "C5 Aircross", year = "2021", vin = "VR7ACYHZRML000000") }
        ui.setContent { Root(e, Screen.Catalog) }
        ui.waitUntil(20000) { ui.onAllNodesWithText("Citroën C5 Aircross 1.5 Diesel CVA8 STT").fetchSemanticsNodes().isNotEmpty() }; shot("23-catalogo")
        ui.onNodeWithText("Citroën C5 Aircross 1.5 Diesel CVA8 STT").performClick(); ui.onNodeWithText("Usar esta ficha").performClick()
        until("ficha") { e.car.value?.diesel == true }; assertEquals("235/55 R18", GarageStore(ctx.filesDir).load().current!!.tires)
    }
    @Test fun catalogSheet() {
        e.addCar(); e.editCar { it.copy(year = "2021").withCatalog(Catalog.search("c5 aircross 1.5 diesel cva8").first()) }
        ui.setContent { Root(e, Screen.Car) }; ui.onNodeWithText("Ficha del fabricante").assertExists(); shot("24-ficha-chile")
    }
    @Test fun catalogMakes() { e.addCar(); ui.setContent { Root(e, Screen.Catalog) }; ui.waitUntil(20000) { ui.onAllNodesWithText("Toyota").fetchSemanticsNodes().isNotEmpty() }; shot("25-marcas") }
    @Test fun failure() { e.connect(Target.Wifi("192.168.0.10", 35000)); until("falla") { e.link.value is Link.Failed }; ui.setContent { Root(e, Screen.Connect) }; ui.onNodeWithText("No se pudo conectar").assertExists(); shot("08-conexion") }
    @Test fun reconnects() { on(); sim!!.broken = true; until("reintento") { e.link.value is Link.Retrying }; assertTrue(e.values.value.isEmpty()); until("vuelve") { e.link.value is Link.On } }
    @Test fun otherScreens() {
        on(); e.startTrip(); Thread.sleep(3500); e.stopTrip(); assertEquals(1, e.trips.value.size); assertTrue(e.trips.value[0].demo); assertTrue(e.trips.value[0].file.readLines().size >= 3)
        var n by androidx.compose.runtime.mutableIntStateOf(0)
        val l = listOf(Screen.Trips to "09-viajes", Screen.More to "10-mas", Screen.Hud to "11-parabrisas", Screen.Accel to "12-aceleracion", Screen.Tiles to "13-mediciones", Screen.Chart(0x0C) to "14-grafico", Screen.Themes to "15-temas", Screen.Alerts to "16-alertas", Screen.Console to "17-consola", Screen.About to "18-acerca", Screen.Codes to "19-codigos", Screen.EditCar to "20-editar")
        ui.setContent { androidx.compose.runtime.key(n) { Root(e, l[n].first) } }
        l.forEachIndexed { i, x -> n = i; ui.waitForIdle(); if (x.first is Screen.Chart) Thread.sleep(700); shot(x.second) }
        e.set { it.copy(theme = "dia") }; n = 0; ui.waitForIdle(); shot("21-dia")
    }
    @Test fun pdf() {
        on(); sim!!.engineOn = false; val d = runBlocking { e.fullScan() }; val pages = mutableListOf<Bitmap>()
        Report(e.car.value, d, ResourcesCompat.getFont(ctx, R.font.saira)!!).draw { Bitmap.createBitmap(1190, 1684, Bitmap.Config.ARGB_8888).also { pages += it; it.eraseColor(Color.WHITE) }.let { Canvas(it).apply { scale(2f, 2f) } } }
        pages.forEachIndexed { i, b -> File("build/shots").mkdirs(); File("build/shots/pdf-${i + 1}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        assertTrue(pages.isNotEmpty()); pages.clear()
        val now = System.currentTimeMillis(); val a = ScanRecord(now - 86400000, listOf("P0301", "P0420"), "Escaneo completo", "", true, mapOf("Motor y emisiones" to listOf("P0301", "P0420"), "Frenos ABS / estabilidad" to listOf("C0035-13"))); val b = ScanRecord(now, listOf("P0420"), "Escaneo completo", "", true, mapOf("Motor y emisiones" to listOf("P0420", "P0171")))
        Report(e.car.value, null, ResourcesCompat.getFont(ctx, R.font.saira)!!, a to b).draw { Bitmap.createBitmap(1190, 1684, Bitmap.Config.ARGB_8888).also { pages += it; it.eraseColor(Color.WHITE) }.let { Canvas(it).apply { scale(2f, 2f) } } }
        assertEquals(1, pages.size); File("build/shots/pdf-comparacion.png").outputStream().use { pages[0].compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
