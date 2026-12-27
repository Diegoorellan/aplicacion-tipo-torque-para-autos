package cl.autoscan.core

enum class Severity(val label: String, val advice: String) {
    ALTA("Alta", "Evita conducir hasta revisarlo. Si la luz de falla parpadea, detente."),
    MEDIA("Media", "Puedes llegar al taller, pero no lo dejes pasar."),
    BAJA("Baja", "No suele impedir conducir. Revísalo cuando puedas."),
    DESCONOCIDA("Sin clasificar", "Depende de la marca. Consulta el manual de servicio del auto."),
}

class DtcInfo(val code: String, val title: String, val known: Boolean, val severity: Severity,
              val system: String, val causes: List<String>, val firstCheck: String)

object Dtc {
    fun code(a: Int, b: Int) = "PCBU"[a shr 6].toString() + (a shr 4 and 3) + "%X%02X".format(a and 0xF, b)

    /** [p] parte en 43/47/4A. En CAN hay un byte de cantidad; sin protocolo conocido se deduce por paridad. */
    fun decode(p: IntArray, can: Boolean?): List<String> {
        val body = p.drop(1)
        val counted = can ?: (body.size % 2 == 1)
        val d = if (counted) body.drop(1).take((body.firstOrNull() ?: 0) * 2) else body
        return d.chunked(2).filter { it.size == 2 && (it[0] != 0 || it[1] != 0) }.map { code(it[0], it[1]) }.distinct()
    }
}

object DtcCatalog {
    private class Cat(val sev: Severity, val system: String, val causes: List<String>, val check: String)

    private val cats: Map<String, Cat> by lazy { rows("/dtc_cat.tsv").associate { r ->
        r[0] to Cat(Severity.valueOf(r[1]), r[2], r[3].split("; "), r[4]) } }
    private val codes: Map<String, List<String>> by lazy { rows("/dtc_es.tsv").associateBy { it[0] } }
    val size get() = codes.size

    private fun rows(f: String) = DtcCatalog::class.java.getResourceAsStream(f)!!.bufferedReader(Charsets.UTF_8)
        .readLines().filter { it.isNotBlank() }.map { it.split('\t') }

    fun info(code: String): DtcInfo {
        val r = codes[code]
        val c = r?.let { cats.getValue(it[2]) }
        if (r != null && c != null) return DtcInfo(code, r[1], true, c.sev, c.system, c.causes, c.check)
        val maker = if (code[0] == 'P') code[1] == '1' || code.matches(Regex("P3[0-3].*")) else code[1] in "12"
        val sys = when (code[0]) { 'P' -> "Motor y transmisión"; 'C' -> "Chasis"; 'B' -> "Carrocería"; else -> "Red de comunicación" }
        return DtcInfo(code, if (maker) "Código propio de la marca" else "Código sin descripción en la app", false,
            Severity.DESCONOCIDA, sys, emptyList(), "Busca “$code” junto con la marca, el modelo y el año del auto.")
    }
    fun search(q: String): List<DtcInfo> = codes.values.filter { it[0].contains(q, true) || it[1].contains(q, true) }.map { info(it[0]) }
}
