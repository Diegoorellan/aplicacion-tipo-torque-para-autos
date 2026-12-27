package cl.autoscan.core

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream
import java.io.OutputStream

/** Clon v2.1 como el de la primera prueba real: queda mudo con ciertos comandos, un carácter lo interrumpe y un Enter solo repite el último comando. */
private class HangingClone(private val car: SimulatedCar, private val hangs: Set<String>, private val dead: Boolean = false) {
    private val out = ArrayDeque<Int>(); private val line = StringBuilder(); private var last = ""; private var stuck = false; var repeats = 0; val seen = mutableListOf<String>()
    private fun say(s: String) { s.forEach { out += it.code } }
    val input = object : InputStream() { override fun read() = out.removeFirst(); override fun available() = out.size }
    val output = object : OutputStream() { override fun write(b: Int) {
        if (stuck) { if (!dead) { stuck = false; say("STOPPED\r\r>") }; return }
        if (b != 13) { if (b != 32) line.append(b.toChar()); return }
        if (line.isEmpty()) repeats++ else last = line.toString(); line.clear(); seen += last
        if (last in hangs) stuck = true else say(car.send(last, 0) + ">")
    } }
    fun session() = ObdSession(StreamTransport(input, output) {}).apply { connect() }
}

class HangingCloneTest {
    private fun off() = SimulatedCar(clone = true).apply { engineOn = false }

    @Test fun silenceOnPermanentCodesDoesNotLoseTheScan() {
        val c = HangingClone(off(), setOf("0A")); val s = c.session(); val r = s.readDtcs()
        assertEquals(listOf("P0301", "P0420"), r.confirmed); assertEquals(listOf("P0171"), r.pending); assertNull(r.permanent); assertFalse(r.incomplete)
        assertEquals("sigue sincronizado", 60.0, s.read(0x05)!!, 0.0); assertEquals(12.4, s.voltage()!!, 0.0); assertEquals("nunca repite el comando", 0, c.repeats)
        s.readDtcs(); assertEquals("no vuelve a pedirlo", 1, c.seen.count { it == "0A" }); assertTrue("recuperado" in s.log.text())
        assertEquals(5, s.scanModules("Nissan").modules.size)
    }
    @Test fun silenceOnPendingCodesIsIncompleteNotClean() { val r = HangingClone(off(), setOf("07")).session().readDtcs(false); assertEquals(2, r.confirmed!!.size); assertNull(r.pending); assertTrue(r.incomplete) }
    @Test fun silenceOnTheVinGivesUpAtOnce() {
        for (h in listOf("0902", "22F190")) { val c = HangingClone(SimulatedCar(clone = true, vin = null).apply { engineOn = false }, setOf(h)); val s = c.session(); assertNull(s.findVin()); assertEquals(h, 1, c.seen.count { it == h }); assertFalse("ATSH745" in c.seen); assertEquals(60.0, s.read(0x05)!!, 0.0) }
    }
    @Test fun silenceWhileConnecting() { val s = HangingClone(off(), setOf("ATDPN", "ATAT1")).session(); assertEquals(6, s.protocol); assertNotNull(s.read(0x05)) }
    @Test fun deadAdapterSaysSo() { val s = HangingClone(off(), setOf("0A"), dead = true).session(); s.readDtcs(); assertThrows(AdapterStuck::class.java) { s.checkAdapter() } }
    @Test fun nonCanCarIsNotBlamedOnTheAdapter() {
        val c = off(); val s = ObdSession(object : ObdTransport by c { override fun send(cmd: String, timeoutMs: Long) = if (cmd == "ATDPN") "A5\r\r" else c.send(cmd, timeoutMs) }).apply { connect() }
        val a = s.checkAdapter(); assertNull(a.fullScan); assertNull(a.checks.first { "Elige" in it.first }.second); assertTrue(a.msPerRead > 0)
    }
}
