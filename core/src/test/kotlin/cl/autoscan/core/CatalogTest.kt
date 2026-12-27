package cl.autoscan.core

import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class CatalogTest {
    private fun rows(c: CatalogCar) = c.groups().flatMap { it.rows }.associate { it.label to it.value }

    @Test fun coversBigMakes() {
        assertTrue(Catalog.all.size > 13_000); assertTrue(Catalog.makes.containsAll("Toyota Nissan Hyundai Kia Chevrolet Suzuki Ford Mazda Peugeot Citroën Volkswagen Mercedes-Benz BMW Audi Honda Subaru Mitsubishi Renault Fiat Jeep Chery MG BYD".split(' ')))
        Catalog.all.forEach { c -> assertTrue(c.raw, c.model.isNotBlank() && c.groups().size >= 2); rows(c).forEach { (k, v) -> assertFalse("$k=$v en ${c.raw}", v.isBlank() || "null" in v || "NaN" in v) } }
    }
    @Test fun findsTheC5() {
        val c = Catalog.search("citroen c5 aircross 1.5 diesel automatico", 2021).first(); val r = rows(c)
        assertEquals("C5 Aircross 1.5 Diesel CVA8 STT", c.name); assertEquals("96 kW (131 CV)", r["Potencia"]); assertEquals("300 Nm a 1.750 rpm", r["Torque máximo"]); assertEquals("1.519 kg", r["Peso en orden de marcha"]); assertEquals("22,9 km/L", r["Mixto"])
        val car = Car("1", vin = "VR7ACYHZRML000000", make = "Citroën", year = "2021").withCatalog(c)
        assertEquals("Citroën C5 Aircross 2021", car.title); assertTrue(car.diesel); assertEquals(1.5, car.displacementL, 0.0); assertEquals(1594, car.massKg); assertEquals("235/55 R18", car.tires)
    }
    @Test fun findsTheTiidaAndOrdersByYear() {
        val r = Catalog.search("nissan tiida 1,6", 2012); assertEquals(2012, r.first().year); assertEquals("Tiida", Catalog.search("tiida (c11)", 2012).first().model)
        assertEquals(r.size, Catalog.search("Nissan Tiida 1.6 2012").size); assertTrue(r.indexOfFirst { it.year == 2011 } < r.indexOfFirst { it.year == 2013 })
        assertEquals("Tiida Elongation", Car("1", make = "Nissan", model = "Versa").withCatalog(r.first()).model)
    }
    @Test fun peugeot2008IsAModelNotAYear() { assertTrue(Catalog.search("peugeot 2008").let { r -> r.isNotEmpty() && r.all { "2008" in it.name } }) }
    @Test fun makeIsNotRepeated() { assertTrue(Catalog.all.none { it.name.startsWith(it.make + " ", true) }) }
    @Test fun nonsenseFindsNothing() { assertTrue(Catalog.search("zzzz").isEmpty()); assertTrue(Catalog.search("  ").isEmpty()); assertTrue(Catalog.search("2012").all { "2012" in it.key }) }
    @Test fun survivesSaveAndVinSheet() {
        val d = Files.createTempDirectory("cat").toFile(); val c = Car("1").withCatalog(Catalog.search("tiida", 2012).first()).withSpecs(mapOf("Make" to "NISSAN", "Model" to "Versa"))
        GarageStore(d).save(Garage(listOf(c), "1")); val b = GarageStore(d).load().current!!
        assertEquals("Tiida Elongation", b.model); assertEquals(rows(Catalog.of(c.specs)!!), rows(Catalog.of(b.specs)!!)); assertEquals("Versa", b.specs["Model"])
    }
}
