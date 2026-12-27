package cl.autoscan.core

import org.junit.Assert.*
import org.junit.Test

/** Motor por ISO 9141-2 y, según [can], otros módulos en CAN. */
private class KLineCar(private val can: String, private val car: SimulatedCar = SimulatedCar(clone = false, vin = null, twoEcus = false).apply { engineOn = false; confirmed = emptyList(); pending = emptyList() }) : ObdTransport by car {
    private var p = 0; private var functional = true; val sent = mutableListOf<String>(); val run get() = car
    override fun send(cmd: String, timeoutMs: Long): String {
        sent += cmd
        when { cmd == "ATZ" -> { p = 0; functional = true }; cmd.startsWith("ATSP") -> p = cmd.drop(4).toInt(16); cmd.startsWith("ATSH") -> functional = cmd == "ATSH7DF"; cmd == "ATDPN" -> return if (p == 6) "6\r\r" else "A3\r\r" }
        if (cmd.startsWith("AT")) return car.send(cmd, timeoutMs)
        if (p == 6) return if (can == "sin red") "CAN ERROR\r\r" else if (functional || can == "mudo") "NO DATA\r\r" else car.send(cmd, timeoutMs)
        return if (cmd == "03" || cmd == "07") "${if (cmd == "03") 43 else 47}000000000000\r\r" else if (cmd == "0A" || cmd.startsWith("09")) "NO DATA\r\r" else car.send(cmd, timeoutMs)
    }
}

class KLineTest {
    private fun open(c: KLineCar) = ObdSession(c).apply { connect(); assertEquals(3, protocol) }
    private fun back(s: ObdSession) { assertEquals("vuelve al motor", 3, s.protocol); assertEquals(60.0, s.read(0x05)!!, 0.0); assertEquals(emptyList<String>(), s.readDtcs().confirmed) }

    @Test fun modulesAreReadOverCan() {
        val c = KLineCar("módulos"); val s = open(c); val r = s.scanModules("Nissan")
        assertEquals(5, r.modules.size); assertEquals("C0035-13", r.modules.first { it.module.tx == 0x740 }.codes[0].full); assertTrue(r.modules.any { it.module.name == "Airbag" }); assertEquals("", r.note); back(s)
        val can = c.sent.subList(c.sent.indexOf("ATSP6"), c.sent.lastIndexOf("ATZ")).filterNot { it.startsWith("AT") }.toSet()
        assertEquals(emptySet<String>(), can - setOf("0100", "3E00", "1081", "10C0", "1003", "1001", "19020D", "1800FF00", "17FF00"))
    }
    @Test fun carWithoutCanSaysSo() { val s = open(KLineCar("sin red")); val r = s.scanModules("Nissan"); assertEquals(0, r.tried); assertTrue("no encontró una red CAN" in r.note); back(s) }
    @Test fun silentModulesAreNotClean() { val s = open(KLineCar("mudo")); val r = s.scanModules("Nissan"); assertTrue(r.modules.isEmpty()); assertTrue(r.tried > 0); assertTrue("ninguno respondió" in r.note); back(s) }
    @Test fun staysOnTheEngineWhenItShould() {
        for ((make, on, text) in listOf(Triple("", false, "Escribe el VIN"), Triple("Suzuki", false, "ISO 9141-2"), Triple("Nissan", true, "apaga el motor"))) {
            val c = KLineCar("módulos"); val s = open(c); c.run.engineOn = on; val r = s.scanModules(make); assertTrue(make, text in r.note); assertFalse("ATSP6" in c.sent)
        }
    }
}
