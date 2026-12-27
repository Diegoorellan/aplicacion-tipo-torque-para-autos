package cl.autoscan.core

/** Lo que el VIN dice del auto. Los campos vacíos son datos que el VIN no trae. */
class VinGuess(val make: String, val model: String, val year: Int?, val displacementL: Double = 0.0, val body: String = "", val diesel: Boolean? = null, val gearbox: String = "") {
    /** Versiones del catálogo chileno que calzan, de la más cercana en año a la más lejana. */
    val options: List<CatalogCar> by lazy {
        val b = Catalog.fold(body)
        Catalog.search("$make $model", year).filter { c -> c.make.equals(make, true) && (displacementL == 0.0 || c.displacementL == displacementL) && (b.isEmpty() || b in Catalog.fold(c.raw.split('\t')[7])) &&
            (diesel == null || c.diesel == diesel) && "GLP" !in c.energy && "EV)" !in c.energy }
            // Una versión homologada muy lejos del año del auto no es la suya.
            .filter { c -> year == null || c.year == null || c.year!! in year - 6..year + 1 }
            .filter { gearbox.isEmpty() || kind(it) == gearbox }
    }
    /** Más de una caja posible: es lo único que hay que preguntar. */
    val gearboxes get() = options.map(::kind).distinct()
    /** null si no hay versiones o si quedan dudas de fondo, como el motor. */
    fun best(box: String = gearbox): CatalogCar? = options.filter { box.isEmpty() || kind(it) == box }.let { l -> if (l.isEmpty() || l.map { it.displacementL to it.diesel }.distinct().size > 1 || box.isEmpty() && gearboxes.size > 1) null else l[0] }
    companion object { fun kind(c: CatalogCar) = if (c.gearbox == "Manual") "Manual" else "Automática" }
}

object Identify {
    /**
     * Sin internet y solo para patrones comprobados:
     * - Nissan C11 hecho en México: vPIC lo llama Versa (nombre en EE. UU.); en Chile es el Tiida. B = 1.8, C = 1.6; 1/A = sedán, 3/C = hatchback.
     * - Citroën VR7AC + YHZ: C5 Aircross 1.5 HDi 96 kW; la S siguiente es la caja automática de 8 marchas.
     */
    fun local(vin: String): VinGuess? {
        if (!Vin.isValid(vin)) return null
        if (vin.startsWith("3N1") && vin.substring(4, 6) == "C1" && vin[3] in "BC")
            return VinGuess("Nissan", "Tiida", Vin.year(vin), if (vin[3] == 'B') 1.8 else 1.6, when (vin[6]) { '1', 'A' -> "Sedán"; '3', 'C' -> "Hatchback"; else -> "" }, false)
        if (vin.startsWith("VR7ACYHZ")) return VinGuess("Citroën", "C5 Aircross", Vin.year(vin)?.takeIf { it >= 2018 }, 1.5, "", true, if (vin[8] == 'S') "Automática" else "")
        return null
    }
    fun online(vin: String, m: Map<String, String>): VinGuess? {
        local(vin)?.let { return it }
        val make = Catalog.makes.firstOrNull { it.equals(m["Make"], true) } ?: return null; val model = m["Model"] ?: return null
        return VinGuess(make, model, m["ModelYear"]?.toIntOrNull() ?: Vin.year(vin), m["DisplacementL"]?.toDoubleOrNull()?.let { Math.round(it * 10) / 10.0 } ?: 0.0,
            when { "Sedan" in m["BodyClass"].orEmpty() -> "Sedán"; "Hatchback" in m["BodyClass"].orEmpty() -> "Hatchback"; else -> "" }, m["FuelTypePrimary"]?.let { it == "Diesel" }, m["TransmissionStyle"]?.let { if ("Manual" in it) "Manual" else "Automática" }.orEmpty())
    }
    fun of(c: Car): VinGuess? = local(c.vin) ?: (c.specs - Catalog.KEY).takeIf { it.isNotEmpty() }?.let { online(c.vin, it) }
}

/** Completa la ficha con el VIN. No toca lo que la persona ya eligió o escribió. */
fun Car.identified(box: String = ""): Car {
    if (Catalog.KEY in specs) return this
    val g = Identify.of(this) ?: return this
    if (model.isNotBlank() && !model.equals(g.model, true)) return this
    val c = g.best(box.ifEmpty { g.gearbox }); val y = year.ifBlank { g.year?.toString().orEmpty() }
    if (c != null) return withCatalog(c).copy(model = g.model, year = y)
    return copy(make = g.make, model = g.model, year = y, displacementL = if (g.displacementL > 0) g.displacementL else displacementL, diesel = g.diesel ?: diesel,
        engine = engine.ifBlank { if (g.displacementL > 0) "${"%.1f".format(java.util.Locale.US, g.displacementL).replace('.', ',')} L" + (if (g.diesel == true) ", diésel" else "") else "" })
}
