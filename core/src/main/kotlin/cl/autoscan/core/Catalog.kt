package cl.autoscan.core

import java.text.Normalizer
import java.util.Locale

/** Una versión homologada en Chile. [raw] es la línea del catálogo y es lo que se guarda con el auto. */
class CatalogCar(val raw: String) {
    private val f = raw.split('\t').let { it + List(maxOf(0, 23 - it.size)) { "" } }
    val make get() = f[0]; val name get() = f[1]; val year = f[2].toIntOrNull(); private val month get() = f[3].toIntOrNull()
    val displacementL get() = f[4].toDoubleOrNull() ?: 0.0
    val energy get() = f[6]; val diesel get() = energy.startsWith("Diésel"); val electric get() = "BEV" in energy
    val curbKg get() = f[18].toIntOrNull()
    val gearbox get() = when (f[5]) { "M" -> "Manual"; "CVT" -> "Automática CVT"; "DCT" -> "Automática de doble embrague"; else -> "Automática" }
    /** Nombre del modelo sin motor, carrocería ni caja. */
    val model: String get() { val n = name.replace(Regex("\\([^)]*\\)"), " ").replace(Regex("\\s+"), " ").trim()
        return n.split(CUT, 2)[0].trim(' ', ',', '-').ifEmpty { n } }
    val summary get() = listOf(if (displacementL > 0) "${es(f[4])} L" else "", energy, gearbox, f[7]).filter { it.isNotBlank() }.joinToString(", ")
    val engine get() = listOf(if (displacementL > 0) "${es(f[4])} L" else "", energy.lowercase().replace(Regex(" \\((.+)\\)")) { " (${it.groupValues[1].uppercase()})" }, power(f[8]).ifEmpty { power(f[9]) }).filter { it.isNotBlank() }.joinToString(", ")
    internal val key = Catalog.fold("$make $name ${f[4]} $energy ${f[7]} " + (if (f[5] == "M") "manual mecanico" else "automatico automatica") + (if (energy.startsWith("Gasolina")) " bencina bencinero" else "") + (if (electric) " electrico" else "") + (if ("EV)" in energy && !electric) " hibrido" else ""))
    private val extra get() = Catalog.extras.firstOrNull { it.make == make && it.name.matches(name) }
    val tires get() = extra?.rows?.firstOrNull { it.label == "Neumáticos" }?.value.orEmpty()

    private fun es(v: String) = v.replace('.', ',')
    private fun power(kw: String) = kw.split(" + ").mapNotNull { it.toDoubleOrNull() }.joinToString(" y ") { "${es("%.0f".format(Locale.US, it))} kW (${Math.round(it * 1.35962)} CV)" }
    fun groups(): List<SpecGroup> {
        fun g(t: String, vararg r: Pair<String, String>) = SpecGroup(t, r.filter { it.second.isNotBlank() }.map { SpecRow(it.first, it.second) })
        fun u(i: Int, unit: String) = if (f[i].isBlank()) "" else "${es(f[i])} $unit"
        val big = { i: Int, unit: String -> f[i].toDoubleOrNull()?.let { "%,d".format(Locale.US, Math.round(it)).replace(',', '.') + " $unit" }.orEmpty() }
        val x = extra
        return listOfNotNull(
            g("Versión", "Marca" to make, "Versión homologada" to name, "Homologada en Chile" to (year?.let { y -> (month?.let { MONTHS[it - 1] + " de " }.orEmpty()) + y }.orEmpty()), "Carrocería" to f[7]),
            g("Motor y caja", "Combustible" to energy, "Cilindrada" to u(4, "L"), "Potencia" to power(f[8]), "Potencia eléctrica" to power(f[9]), "Transmisión" to gearbox, "Norma de emisiones" to f[10].takeIf { it != "N/A" }.orEmpty(), "Batería" to u(21, "kWh"), "Conector de carga" to f[22]),
            g(when (f[11]) { "W" -> "Rendimiento oficial (ciclo WLTC)"; "P" -> "Rendimiento oficial, ponderado con carga"; "D" -> "Rendimiento oficial con gasolina"; else -> "Rendimiento oficial" },
                "Ciudad" to u(13, "km/L"), "Carretera" to u(14, "km/L"), (if (f[11] == "P") "Combustible" else "Mixto") to u(15, "km/L"), "Eléctrico" to u(16, "km/kWh"), "CO₂" to u(12, "g/km")),
            g("Peso y medidas", "Peso en orden de marcha" to big(18, "kg"), "Peso bruto máximo" to (if (x?.rows?.any { it.label == "Peso máximo autorizado" } == true) "" else big(17, "kg")), "Distancia entre ejes" to big(19, "mm"), "Ancho" to big(20, "mm")),
            x?.let { SpecGroup("Ficha del fabricante", it.rows + SpecRow("Fuente", it.source)) },
        ).filter { it.rows.isNotEmpty() }
    }
    private companion object {
        val CUT = Regex("\\s+(?=\\d{1,2}[.,]\\d)|\\s+(?=(?:DOHC|SOHC|Lts|Station|Sed[aá]n|Hatchback|Pick|Furg[oó]n|Coup[eé]|Minibus|Cabriolet|Camioneta|Tipo Jeep|\\dP\\b|T/[AM]|4x[24]|[AM]T\\b|Motor|Di[eé]sel)\\b)", RegexOption.IGNORE_CASE)
        val MONTHS = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
    }
}

/** Catálogo sin conexión: nómina oficial del 3CV, Subsecretaría de Transportes de Chile (tools/gen_catalog.py). */
object Catalog {
    const val KEY = "catalogo_cl"
    internal class Extra(val make: String, val name: Regex, val source: String, val rows: List<SpecRow>)
    private fun lines(f: String) = Catalog::class.java.getResourceAsStream(f)!!.bufferedReader(Charsets.UTF_8).useLines { s -> s.filter { it.isNotBlank() && it[0] != '#' }.toList() }
    internal val extras by lazy { lines("/catalogo_extra.tsv").map { l -> val (m, n, s, r) = l.split('\t'); Extra(m, Regex(n), s, r.split('|').map { val (a, b) = it.split('=', limit = 2); SpecRow(a, b) }) } }
    val all: List<CatalogCar> by lazy { lines("/catalogo_cl.tsv").map(::CatalogCar) }
    /** Marcas, de la que tiene más versiones a la que tiene menos. */
    val makes: List<String> by lazy { all.groupingBy { it.make }.eachCount().entries.sortedByDescending { it.value }.map { it.key } }

    fun fold(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase(Locale.ROOT).replace(Regex("(?<=\\d),(?=\\d)"), ".")

    /** Todas las palabras deben aparecer. Con [year], primero lo homologado ese año o justo antes. */
    fun search(q: String, year: Int? = null): List<CatalogCar> {
        val w = fold(q).split(Regex("[\\s,]+")).filter { it.isNotEmpty() }
        if (w.isEmpty()) return emptyList()
        fun hits(t: List<String>) = all.filter { c -> t.all { it in c.key } }
        var y = year; var r = hits(w)
        if (r.isEmpty()) w.firstOrNull { it.matches(Regex("(19[89]|20[0-3])\\d")) }?.let { t -> val rest = w - t; if (rest.isNotEmpty()) { y = t.toInt(); r = hits(rest) } }
        return r.sortedWith(compareBy({ c -> val a = c.year; val b = y; if (b == null) -(a ?: 0) else if (a == null) 999 else if (a <= b) b - a else 100 + a - b }, { it.name }))
    }
    fun of(specs: Map<String, String>) = specs[KEY]?.let(::CatalogCar)
}

fun Car.withCatalog(v: CatalogCar) = copy(make = v.make, model = v.model, engine = v.engine, displacementL = v.displacementL, diesel = v.diesel, massKg = v.curbKg?.let { it + 75 } ?: massKg,
    tires = tires.ifBlank { v.tires }, specs = specs + (Catalog.KEY to v.raw))
