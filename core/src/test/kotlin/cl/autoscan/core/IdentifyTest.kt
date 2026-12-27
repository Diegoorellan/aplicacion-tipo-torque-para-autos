package cl.autoscan.core

import org.junit.Assert.*
import org.junit.Test

class IdentifyTest {
    // Series inventadas: solo importan los primeros caracteres.
    private val tiida = "3N1CC1AD0CK000000"; private val c5 = "VR7ACYHZSMY000000"
    private fun car(v: String) = Car("1", vin = v)

    @Test fun citroenIsFullyRecognised() { val c = car(c5).identified(); assertEquals("Citroën C5 Aircross 2021", c.title); assertTrue(c.diesel); assertEquals("235/55 R18", c.tires); assertEquals("C5 Aircross 1.5 Diesel CVA8 STT", Catalog.of(c.specs)!!.name) }
    @Test fun tiidaOnlyAsksTheGearbox() {
        val g = Identify.local(tiida)!!; assertEquals(setOf("Manual", "Automática"), g.gearboxes.toSet())
        val c = car(tiida).identified(); assertEquals("Nissan Tiida 2012", c.title); assertEquals(1.6, c.displacementL, 0.0); assertFalse(Catalog.KEY in c.specs)
        val a = c.identified("Automática"); assertEquals("Nissan Tiida 2012", a.title); assertTrue("Sedán 4P T/A" in Catalog.of(a.specs)!!.name); assertEquals("Manual", Catalog.of(c.identified("Manual").specs)!!.gearbox)
        assertEquals(1.8, Identify.local("3N1BC1CD0CK000000")!!.displacementL, 0.0); assertTrue(Identify.local("3N1BC1CD0CK000000")!!.options.all { "Hatchback" in it.name })
    }
    @Test fun neverOverridesThePerson() { val c = car(tiida).copy(make = "Nissan", model = "V16"); assertEquals("V16", c.identified().model); val k = car(c5).withCatalog(Catalog.search("c5 aircross cvm6").first()); assertEquals(k.specs, k.identified().specs) }
    @Test fun unknownVinsAreNotGuessed() { assertNull(Identify.local("1HGCM82633A004352")); assertNull(Identify.local("3N1AB7AP8HY250000")); assertNull(Identify.local("")); assertEquals("Mi auto", car("1HGCM82633A004352").identified().title) }
    @Test fun onlineAnswerFindsTheChileanVersion() {
        val c = car("3N1CN7AP0HK000000").withSpecs(mapOf("Make" to "NISSAN", "Model" to "Versa", "ModelYear" to "2017", "DisplacementL" to "1.6", "BodyClass" to "Sedan/Saloon", "FuelTypePrimary" to "Gasoline")).identified()
        assertEquals("Nissan Versa 2017", c.title); assertTrue(Identify.of(c)!!.options.isNotEmpty())
    }
    @Test fun vinIsFoundByEveryRoute() {
        for (by in listOf("7DF:0902", "7E0:0902", "7E0:22F190", "7E0:1A90", "7E0:2181", "745:22F190", "752:1A90")) {
            val s = ObdSession(SimulatedCar(vin = tiida, vinBy = by).apply { engineOn = false }).apply { connect() }
            assertEquals(by, tiida, s.findVin()); assertEquals("sigue leyendo el motor", 60.0, s.read(0x05)!!, 0.0); assertFalse(tiida.map { "%02X".format(it.code) }.joinToString("").substring(0, 12) in s.log.text())
        }
    }
    private fun sent(c: SimulatedCar): List<String> { val l = mutableListOf<String>(); val s = ObdSession(object : ObdTransport by c { override fun send(cmd: String, timeoutMs: Long): String { l += cmd; return c.send(cmd, timeoutMs) } }).apply { connect() }; assertNull(s.findVin()); return l }
    @Test fun runningEngineOnlyAsksTheEngine() { val l = sent(SimulatedCar(vin = null)); assertTrue("ATSH7E0" in l); assertFalse(l.any { it == "ATSH745" || it == "ATSH740" }) }
    @Test fun onlyReadsAreSent() { val l = sent(SimulatedCar(vin = null).apply { engineOn = false }); assertTrue("ATSH745" in l); assertEquals(emptyList<String>(), l.filterNot { it.startsWith("AT") || it.startsWith("01") || it in setOf("0902", "22F190", "1A90", "2181") }); assertTrue(l.lastIndexOf("ATSH7DF") > l.indexOf("ATSH745")) }
}
