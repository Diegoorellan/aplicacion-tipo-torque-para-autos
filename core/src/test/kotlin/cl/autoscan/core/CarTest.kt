package cl.autoscan.core

import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class CarTest {
    private val vpic = Vpic.parse(CarTest::class.java.getResource("/vpic.json")!!.readText())

    @Test fun vin() {
        val v = Vin.decode("1HGCM82633A004352")!!
        assertEquals("Honda", v.maker); assertEquals("Estados Unidos", v.country); assertTrue(v.checkOk); assertEquals(2003, Vin.year(v.vin, 2026))
        assertEquals("1M8GDM9AXKP042788"[8], Vin.checkDigit("1M8GDM9AXKP042788"))
        assertEquals("Nissan", Vin.decode("3N1AB7AP8HY250000")!!.maker); assertEquals("México", Vin.decode("3N1AB7AP8HY250000")!!.country)
        assertEquals("Chery", Vin.decode("LVVDB11B0ND000001")!!.maker); assertEquals("Hyundai", Vin.decode("KMHCT41BAHU123456")!!.maker); assertEquals("Corea del Sur", Vin.decode("KMHCT41BAHU123456")!!.country)
        assertEquals("Chevrolet", Vin.decode("9BGKS48U0JG123456")!!.maker); assertEquals("Brasil", Vin.decode("9BGKS48U0JG123456")!!.country)
        val c5 = Vin.decode("VR7ACYHZRML000000")!!
        assertEquals("Citroën", c5.maker); assertEquals("Francia", c5.country); assertNull(c5.year); assertEquals("Nissan", Vin.decode("3N1BC1CP0CK200000")!!.maker)
        assertNull(Vin.decode("1HGCM82633A00435")); assertNull(Vin.decode("IOQ45678901234567")); assertFalse(Vin.isValid("00000000000000000"))
    }
    @Test fun specs() {
        val g = Vpic.groups(vpic)
        val all = g.flatMap { it.rows }.associate { it.label to it.value }
        assertEquals("1408 kg", all["Peso en vacío"]); assertEquals("Gasolina", all["Combustible"]); assertEquals("2700 mm", all["Distancia entre ejes"]); assertEquals("130", all["Potencia (hp)"])
        assertTrue(all.size > 35); assertFalse(all.values.contains("Not Applicable"))
        val c = Car("a").withSpecs(vpic)
        assertEquals("Nissan Sentra 2017", c.title); assertEquals(1.8, c.displacementL, .01); assertEquals("1.8 L, 4 cil.", c.engine)
        assertEquals("Mi marca", Car("a", make = "Mi marca").withSpecs(vpic).make)
    }
    @Test fun storeSurvivesDamage() {
        val d = Files.createTempDirectory("g").toFile(); val s = GarageStore(d)
        val g = Garage().update(Car("1", name = "Uno", specs = vpic, scans = listOf(ScanRecord(5, listOf("P0301"), "Lectura", "x", false)), maintenance = listOf(Maintenance("m", "Aceite", 10000, 12, 100, 7))))
        s.save(g); assertEquals(g, GarageStore(d).load())
        s.save(g.update(Car("2")))
        java.io.File(d, "garaje.json").writeText("{roto")
        assertEquals(g, GarageStore(d).load())
        assertTrue(d.list()!!.any { it.contains("danado") })
    }
    @Test fun maintenanceDue() {
        val m = Maintenance("m", "Aceite", 10000, 12, 50000, 0)
        assertEquals(.5, m.used(55000, 0), .01); assertTrue(m.used(50000, 400L * 86_400_000) > 1); assertEquals(0.0, m.used(0, 0), .0)
    }
    @Test fun estimates() {
        val v = mapOf(0x0C to 2200.0, 0x0D to 100.0, 0x10 to 18.0)
        val d = Estimates.derived(v, Car("a"))
        assertEquals(5.92, d[Pids.L100]!!, .05); assertTrue(d[Pids.KW]!! in 15.0..30.0)
        assertNull(Estimates.derived(v, Car("a", diesel = true))[Pids.L100])
        assertNull(Estimates.derived(mapOf(0x0C to 2200.0, 0x0D to 100.0), Car("a"))[Pids.LPH])
        assertNull(Estimates.derived(mapOf(0x0C to 800.0, 0x0D to 0.0, 0x10 to 3.0), Car("a"))[Pids.L100])
        val map = Estimates.airFlow(mapOf(0x0B to 40.0, 0x0C to 2200.0, 0x0F to 25.0), 1.8)!!
        assertTrue("$map", map in 8.0..18.0)
    }
    @Test fun accel() {
        val a = AccelTimer(100.0)
        a.update(0.0, 60.0); assertEquals(AccelTimer.State.STOP_FIRST, a.state)
        a.update(1.0, 0.0); a.update(2.0, 0.0); a.update(3.0, 10.0); a.update(10.0, 90.0); a.update(11.0, 110.0)
        assertEquals(AccelTimer.State.DONE, a.state); assertEquals(8.5, a.elapsed, .01)
    }
    @Test fun tripIgnoresGaps() {
        val t = TripStats(); for (i in 0..3600) t.add(i.toDouble(), mapOf(0x0D to 60.0, Pids.LPH to 6.0))
        assertEquals(60.0, t.km, .1); assertEquals(10.0, t.l100!!, .1)
        t.add(9000.0, mapOf(0x0D to 60.0)); assertEquals(60.0, t.km, .1)
    }
    @Test fun alertsFireOnce() {
        val a = AlertMonitor(); val l = AlertLimits()
        assertEquals(1, a.check(mapOf(0x05 to 112.0), l).size); assertEquals(0, a.check(mapOf(0x05 to 113.0), l).size)
        a.check(mapOf(0x05 to 95.0), l); assertEquals(1, a.check(mapOf(0x05 to 112.0), l).size)
        assertEquals(0, a.check(mapOf(0x0C to 0.0, Pids.VOLT to 12.2), l).size); assertEquals(1, a.check(mapOf(0x0C to 1500.0, Pids.VOLT to 12.2), l).size)
    }
}
