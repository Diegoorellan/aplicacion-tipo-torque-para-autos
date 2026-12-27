package cl.autoscan.core

import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class ModulesTest {
    private fun off(clone: Boolean = false) = SimulatedCar(clone = clone).apply { engineOn = false }
    private fun open(c: ObdTransport) = ObdSession(c).apply { connect() }
    private fun h(s: String) = ElmParser.bytes(s.replace(" ", ""))

    @Test fun readsEveryKindOfModuleAndRestoresTheEngine() {
        val s = open(off()); val f = s.scanModules("Nissan"); val m = f.modules.associateBy { it.module.tx }
        assertEquals(setOf(0x740, 0x742, 0x743, 0x745, 0x752), m.keys)
        assertEquals(listOf("C0035-13" to CodeState.ACTIVE, "C0040-1F" to CodeState.STORED), m[0x740]!!.codes.map { it.full to it.state })
        assertEquals(ModuleState.CLEAN, m[0x742]!!.state); assertEquals(ModuleState.CLEAN, m[0x743]!!.state)
        assertEquals(listOf("U1000"), m[0x745]!!.codes.map { it.full }); assertEquals(ModuleState.REFUSED, m[0x752]!!.state); assertEquals("Pide autorización de la marca", m[0x752]!!.note)
        assertEquals(0.0, s.read(0x0C)!!, 0.0); assertEquals(listOf("P0301", "P0420"), s.readDtcs().confirmed)
    }
    @Test fun refusesWithTheEngineRunningOrUnknown() {
        val c = SimulatedCar(); val f = open(c).scanModules("Nissan"); assertTrue(f.modules.isEmpty()); assertTrue(f.note, "apaga el motor" in f.note)
        c.rpmSilent = true; assertTrue("No se pudo confirmar" in open(c).scanModules("Nissan").note)
    }
    @Test fun onlyReadCommandsAreSent() {
        val sent = mutableListOf<String>(); val c = off()
        val s = open(object : ObdTransport by c { override fun send(cmd: String, timeoutMs: Long): String { sent += cmd; return c.send(cmd, timeoutMs) } }); sent.clear()
        listOf("Nissan", "Citroën", "Toyota", "Marca rara").forEach { s.scanModules(it) }; s.selfTests(); s.checkAdapter()
        val ok = setOf("3E00", "1081", "10C0", "1003", "1001", "19020D", "1800FF00", "17FF00")
        assertTrue(sent.filter { !it.startsWith("AT") && it !in ok && !it.startsWith("01") && !it.startsWith("06") }.toString(), sent.all { it.startsWith("AT") || it in ok || it.startsWith("01") || it.startsWith("06") })
    }
    @Test fun cheapCloneNeverCallsACutReplyClean() {
        val m = open(off(clone = true)).scanModules("Nissan").modules.associateBy { it.module.tx }
        assertEquals(ModuleState.INCOMPLETE, m[0x740]!!.state); assertEquals(ModuleState.CLEAN, m[0x743]!!.state)
    }
    @Test fun adapterWithoutHeaders() {
        val c = off(); val s = open(object : ObdTransport by c { override fun send(cmd: String, timeoutMs: Long) = if (cmd.startsWith("ATSH") && cmd != "ATSH7DF") "?\r\r" else c.send(cmd, timeoutMs) })
        assertTrue("no permite elegir" in s.scanModules("Nissan").note); assertEquals(false, s.checkAdapter().fullScan); assertEquals(0.0, s.read(0x0C)!!, 0.0)
    }
    @Test fun citroenExplainsThePins() { val c = off(); val s = open(object : ObdTransport by c { override fun send(cmd: String, timeoutMs: Long) = if (cmd in setOf("3E00", "1081")) "NO DATA\r\r" else c.send(cmd, timeoutMs) }); assertTrue("pines 3 y 8" in s.scanModules("Citroën").note) }
    @Test fun stopWorks() { val s = open(off()); var n = 0; val f = s.scanModules("Nissan", { n++ >= 2 }); assertTrue(f.stopped); assertEquals(2, f.tried); assertNotNull(s.read(0x0C)) }
    @Test fun lostConnectionIsReported() {
        val c = off(); val s = open(object : ObdTransport by c { override fun send(cmd: String, timeoutMs: Long): String { if (cmd == "19020D") c.broken = true; return c.send(cmd, timeoutMs) } })
        assertThrows(java.io.IOException::class.java) { s.scanModules("Nissan") }
    }
    @Test fun badlyShapedRepliesAreNotDecoded() {
        assertNull(ModuleCodes.uds(h("59 02 FF 40 35 13"))); assertNull(ModuleCodes.kwp(h("58 02 D0 00 20"))); assertEquals(0, ModuleCodes.kwp(h("58 00"))!!.size)
        assertEquals("solo probada, sin falla", 0, ModuleCodes.uds(h("59 02 FF 40 35 13 50"))!!.size)
    }
    @Test fun announcedButMissingReplyIsIncomplete() { assertTrue(ElmParser.parse("00B\r\r", "19020D", HeaderMode.NONE).incomplete) }
    @Test fun brandMaps() {
        assertTrue(ModuleMap.forMake("CITROËN").second); assertTrue(ModuleMap.forMake("Mercedes-Benz").first.first().tx == 0x7E1 && !ModuleMap.forMake("Mercedes-Benz").second); assertFalse(ModuleMap.forMake("").second)
        // Fuera del rango de diagnóstico 700-7FF solo se transmite en la marca que lo usa.
        listOf("Nissan", "Renault", "Toyota", "Kia", "Ford", "Audi", "Subaru", "Jeep", "Suzuki").forEach { b -> assertTrue(b, ModuleMap.forMake(b).first.all { it.tx in 0x700..0x7FF }) }
    }
    @Test fun selfTests() {
        val t = open(SimulatedCar()).selfTests()!!; assertEquals(6, t.size)
        val cat = t.first { it.monitor == "Catalizador, banco 1" }; assertEquals(.9375, cat.value, 1e-6); assertFalse(cat.passed); assertTrue(t.first { "Sonda" in it.monitor }.let { it.passed && it.unit == "mV" })
        assertFalse(t.first { it.monitor.endsWith("cilindro 1") }.passed); assertTrue(t.first { it.monitor.endsWith("cilindro 2") }.passed)
        assertEquals("cero fallas no está cerca de fallar", 1.0, t.first { it.monitor.endsWith("cilindro 2") }.margin, 0.0); assertEquals(.05, SelfTest("", "", 19.0, 0.0, 20.0, "", true).margin, 1e-9)
        val neg = SelfTests.parse(h("46 A1 0B 81 FF FE FF F0 00 10")).single(); assertEquals(-2.0, neg.value, 0.0); assertTrue(neg.passed); assertFalse(SelfTests.parse(h("46 A1 0B 24 00 00 00 00 00 00")).single().run); assertTrue(SelfTests.parse(h("46 A1 0B")).isEmpty())
    }
    @Test fun comparisonIgnoresWhatWasNotRead() {
        val c = Comparison(mapOf("Motor" to listOf("P0301", "P0420"), "ABS" to listOf("C0035")), mapOf("Motor" to listOf("P0420", "P0171")))
        assertEquals(listOf("Motor" to "P0301"), c.gone); assertEquals(listOf("Motor" to "P0171"), c.new); assertEquals(listOf("Motor" to "P0420"), c.same); assertEquals(listOf("ABS"), c.notCompared)
    }
    @Test fun adapterCheck() { val a = open(off()).checkAdapter(); assertTrue(a.fullScan == true && a.longReplies); assertTrue(a.msPerRead > 0); assertFalse(open(off(true)).checkAdapter().longReplies) }
    @Test fun logHidesTheVin() { val s = open(SimulatedCar()); s.vin(); val l = s.log.text(); assertTrue("[VIN oculto]" in l && "010C" in l); assertFalse("484743" in l) }
    @Test fun scanWithModulesSurvivesSaving() {
        val d = Files.createTempDirectory("m").toFile(); GarageStore(d).save(Garage(listOf(Car("1", scans = listOf(ScanRecord(1, listOf("P0301"), "x", "", false, mapOf("ABS" to listOf("C0035-13"), "Tablero" to emptyList()))))), "1"))
        assertEquals(mapOf("ABS" to listOf("C0035-13"), "Tablero" to emptyList()), GarageStore(d).load().current!!.scans[0].modules)
        java.io.File(d, "garaje.json").let { f -> f.writeText(f.readText().replace(Regex(",?\"m\":\\{[^}]*\\}"), "").replace("{,", "{")) }; assertEquals(listOf("P0301"), GarageStore(d).load().current!!.scans[0].systems["Motor y emisiones"])
    }
}
