package cl.autoscan.core

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

class ProtocolTest {
    private fun one(raw: String, cmd: String, h: HeaderMode = HeaderMode.NONE) = ElmParser.parse(raw, cmd, h)
    private fun session(c: SimulatedCar = SimulatedCar()) = ObdSession(c).also { it.connect() }

    @Test fun rpmAndTemp() {
        assertEquals(1726.0, Pids[0x0C]!!.decode(intArrayOf(0x1A, 0xF8))!!, .01)
        assertEquals(83.0, Pids[0x05]!!.decode(intArrayOf(0x7B))!!, .01)
        assertNull(Pids[0x0C]!!.decode(intArrayOf(0x1A)))
        val p = one("010C\r41 0C 1A F8 \r\r", "010C").forMode(1).single()
        assertArrayEquals(intArrayOf(0x41, 0x0C, 0x1A, 0xF8), p.bytes)
    }
    @Test fun noDataAndErrors() {
        assertTrue(one("NO DATA\r", "03").noData); assertTrue(one("SEARCHING...\rUNABLE TO CONNECT\r", "0100").error != null)
        assertEquals(1, one("SEARCHING...4100BE3EB811\r", "0100").payloads.size)
        assertTrue(one("4100BE<RX ERROR\r", "0100").incomplete)
    }
    @Test fun multiFrameVin() {
        val a = one("014\r0:490201314847\r1:434D3832363333\r2:41303034333532\r", "0902").forMode(9).single()
        assertEquals(20, a.bytes.size)
    }
    @Test fun interleavedEcusWithHeaders() {
        val r = one("7E8100A4304 01010102\r7E9100A430403010302\r7E82101030104 000000\r7E92103030304 000000\r", "03", HeaderMode.CAN11)
        assertEquals(2, r.payloads.size); assertFalse(r.incomplete)
        assertEquals(listOf("P0101", "P0102", "P0103", "P0104"), Dtc.decode(r.payloads[0].bytes, true))
    }
    @Test fun interleavedWithoutHeadersIsNotGuessed() {
        val r = one("00A\r0:430401010102\r00A\r0:430403010302\r1:01030104000000\r1:03030304000000\r", "03")
        assertTrue(r.payloads.isEmpty()); assertTrue(r.incomplete)
    }
    @Test fun lostFrameIsIncomplete() = assertTrue(one("7E8101449020131 4847\r7E8224130303433 3532\r", "0902", HeaderMode.CAN11).let { it.incomplete && it.payloads.isEmpty() })

    @Test fun dtcDecoding() {
        assertEquals("P0301", Dtc.code(0x03, 0x01)); assertEquals("U0100", Dtc.code(0xC1, 0x00)); assertEquals("C0035", Dtc.code(0x40, 0x35)); assertEquals("B1A2F", Dtc.code(0x9A, 0x2F))
        assertEquals(listOf("P0133"), Dtc.decode(intArrayOf(0x43, 1, 0x33, 0, 0, 0, 0), false))
        assertEquals(listOf("P0133"), Dtc.decode(intArrayOf(0x43, 1, 1, 0x33), null))
        assertEquals(emptyList<String>(), Dtc.decode(intArrayOf(0x43, 0), true))
    }
    @Test fun catalog() {
        assertTrue(DtcCatalog.size > 480)
        assertTrue(DtcCatalog.info("P0301").title.contains("cilindro 1")); assertEquals(Severity.ALTA, DtcCatalog.info("P0301").severity)
        assertTrue(DtcCatalog.info("P0141").title.contains("sensor 2")); assertTrue(DtcCatalog.info("P0161").title.contains("banco 2, sensor 2"))
        val m = DtcCatalog.info("P1234"); assertFalse(m.known); assertTrue(m.title.contains("marca")); assertFalse(DtcCatalog.info("P0999").title.contains("marca"))
        DtcCatalog.search("P").forEach { assertTrue(it.known && it.causes.isNotEmpty()) }
    }

    @Test fun fullSession() {
        val s = session()
        assertEquals(HeaderMode.CAN11, s.headers); assertTrue(0x0C in s.supported && 0xA6 in s.supported)
        assertTrue(s.read(0x0C)!! > 500); assertNull(s.read(0x5E))
        val d = s.readDtcs()
        assertEquals(listOf("P0301", "P0420"), d.confirmed); assertEquals(listOf("P0171"), d.pending); assertEquals(listOf("P0420"), d.permanent); assertFalse(d.incomplete)
        assertEquals("P0301", s.freezeFrame()!!.code); assertTrue(s.freezeFrame()!!.values.size > 8)
        val r = s.readiness()!!; assertTrue(r.mil); assertEquals(2, r.count); assertTrue(r.monitors.any { !it.complete })
        val e = s.ecuInfo()
        assertEquals("1HGCM82633A004352", e.vin); assertEquals(listOf("DEMO-CAL-2003"), e.calIds); assertEquals(listOf("1A2B3C4D"), e.cvns); assertEquals("Gasolina", e.fuel); assertTrue(e.odometerKm!! > 128000)
        assertEquals(14.1, s.voltage()!!, .2)
    }
    @Test fun cloneAdapterStillWorks() {
        val s = session(SimulatedCar(clone = true))
        assertTrue(s.limitedAdapter); assertEquals(HeaderMode.NONE, s.headers)
        assertTrue(s.read(0x0C)!! > 500); assertEquals(listOf("P0301", "P0420"), s.readDtcs().confirmed); assertEquals("1HGCM82633A004352", s.vin())
    }
    @Test fun manyCodesMultiFrame() {
        val l = listOf("P0301", "P0302", "P0303", "P0420", "U0100")
        for (clone in listOf(true, false)) assertEquals(l, session(SimulatedCar(clone = clone, twoEcus = false).apply { confirmed = l }).readDtcs().confirmed)
    }
    @Test fun carWithoutVin() = assertNull(session(SimulatedCar(vin = null)).vin())

    @Test fun dieselIsDetected() {
        assertEquals(false, session().isDiesel()); assertEquals(true, session(SimulatedCar(diesel = true)).isDiesel())
        assertEquals(true, session(SimulatedCar(diesel = true, fuelPid = false)).isDiesel()); assertEquals(false, session(SimulatedCar(fuelPid = false)).isDiesel())
    }
    @Test fun clearIsGuarded() {
        val c = SimulatedCar(); val s = session(c)
        assertTrue(s.clearDtcs() is ClearResult.Blocked); assertEquals(2, c.confirmed.size)
        c.engineOn = false; c.rpmSilent = true
        assertTrue(s.clearDtcs() is ClearResult.Blocked); assertEquals(2, c.confirmed.size)
        c.rpmSilent = false
        assertEquals(ClearResult.Ok, s.clearDtcs()); assertEquals(emptyList<String>(), s.readDtcs().confirmed); assertNull(s.freezeFrame())
    }
    @Test fun consoleIsReadOnly() {
        val s = session()
        for (bad in listOf("04", "0 4", "2E F190 01", "3101", "ATPP0CSV23", "ATSP6", "08", "10 03", "ATZ", "")) assertTrue(bad, runCatching { s.console(bad) }.exceptionOrNull() is ObdException || ObdSession.isReadOnly(bad.filterNot { it.isWhitespace() }).not())
        assertFalse(ObdSession.isReadOnly("04")); assertTrue(s.console("01 0c").contains("410C")); assertTrue(s.console("atrv").contains("V"))
    }
    @Test fun lostConnectionThrows() {
        val c = SimulatedCar(); val s = session(c); c.broken = true
        assertTrue(runCatching { s.read(0x0C) }.exceptionOrNull() is IOException)
    }
    @Test fun lateReplyIsNotMixed() {
        val q = ArrayDeque<Byte>()
        val input = object : InputStream() { override fun read() = if (q.isEmpty()) -1 else q.removeFirst().toInt(); override fun available() = q.size }
        fun say(s: String) = s.forEach { q.addLast(it.code.toByte()) }
        // La respuesta a 010C llega tarde, justo cuando la app ya se está recuperando.
        val out = object : ByteArrayOutputStream() { override fun flush() { val c = toString(); reset(); when (c) { "ATE0\r" -> say("410C1AF8\r>OK\r>"); "010D\r" -> say("410D32\r>") } } }
        val t = StreamTransport(input, out) {}
        assertTrue(runCatching { t.send("010C", 30) }.exceptionOrNull() is ObdTimeout)
        assertEquals("410D32\r", t.send("010D", 500))
    }
}
