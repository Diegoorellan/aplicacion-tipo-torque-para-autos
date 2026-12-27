package cl.autoscan.core

import kotlin.math.abs

/** Resultado de una autoprueba del motor (servicio 06 en CAN), con los límites que fijó el fabricante. */
class SelfTest(val monitor: String, val test: String, val value: Double, val min: Double, val max: Double, val unit: String, val run: Boolean) {
    val passed get() = value in min..max
    /** Cuánto falta para el límite más cercano, de 0 a 1. Un mínimo de cero no es un límite real: 0 fallas de encendido es lo ideal. */
    val margin: Double get() = if (max <= min) 1.0 else ((if (min == 0.0) max - value else minOf(value - min, max - value)) / (max - min)).coerceIn(0.0, 1.0)
    val decimals get() = maxOf(abs(value), if (abs(max) < 1e4) abs(max) else 0.0).let { if (it >= 100 || unit == "" && value % 1 == 0.0) 0 else if (it >= 10) 1 else if (it >= 1) 2 else 3 }
}

object SelfTests {
    // Escalas de SAE J1979, anexo E: factor, desplazamiento, unidad. Desde 0x80 el valor lleva signo.
    private val U = mapOf(0x01 to Triple(1.0, 0.0, ""), 0x02 to Triple(.1, 0.0, ""), 0x03 to Triple(.01, 0.0, ""), 0x04 to Triple(.001, 0.0, ""), 0x05 to Triple(.0000305, 0.0, ""), 0x06 to Triple(.000305, 0.0, ""), 0x07 to Triple(.25, 0.0, "rpm"), 0x08 to Triple(.01, 0.0, "km/h"), 0x09 to Triple(1.0, 0.0, "km/h"),
        0x0A to Triple(.122, 0.0, "mV"), 0x0B to Triple(.001, 0.0, "V"), 0x0C to Triple(.01, 0.0, "V"), 0x0D to Triple(.00390625, 0.0, "mA"), 0x0E to Triple(.001, 0.0, "A"), 0x0F to Triple(.01, 0.0, "A"), 0x10 to Triple(.001, 0.0, "s"), 0x11 to Triple(.1, 0.0, "s"), 0x12 to Triple(1.0, 0.0, "s"),
        0x13 to Triple(.001, 0.0, "Ω"), 0x14 to Triple(1.0, 0.0, "Ω"), 0x15 to Triple(1.0, 0.0, "kΩ"), 0x16 to Triple(.1, -40.0, "°C"), 0x17 to Triple(.01, 0.0, "kPa"), 0x18 to Triple(.0117, 0.0, "kPa"), 0x19 to Triple(.079, 0.0, "kPa"), 0x1A to Triple(1.0, 0.0, "kPa"), 0x1B to Triple(10.0, 0.0, "kPa"), 0x1C to Triple(.01, 0.0, "°"), 0x1D to Triple(.5, 0.0, "°"),
        0x1E to Triple(.0000305, 0.0, "λ"), 0x20 to Triple(.00390625, 0.0, ""), 0x21 to Triple(.001, 0.0, "Hz"), 0x22 to Triple(1.0, 0.0, "Hz"), 0x24 to Triple(1.0, 0.0, ""), 0x25 to Triple(1.0, 0.0, "km"), 0x27 to Triple(.01, 0.0, "g/s"), 0x28 to Triple(1.0, 0.0, "g/s"), 0x2F to Triple(.01, 0.0, "%"), 0x30 to Triple(.001526, 0.0, "%"), 0x34 to Triple(1.0, 0.0, "min"), 0x35 to Triple(.01, 0.0, "s"),
        0x81 to Triple(1.0, 0.0, ""), 0x82 to Triple(.1, 0.0, ""), 0x83 to Triple(.01, 0.0, ""), 0x84 to Triple(.001, 0.0, ""), 0x85 to Triple(.0000305, 0.0, ""), 0x86 to Triple(.000305, 0.0, ""), 0x8A to Triple(.122, 0.0, "mV"), 0x8B to Triple(.001, 0.0, "V"), 0x8C to Triple(.01, 0.0, "V"), 0x8D to Triple(.00390625, 0.0, "mA"), 0x8E to Triple(.001, 0.0, "A"),
        0x90 to Triple(.001, 0.0, "s"), 0x96 to Triple(.1, 0.0, "°C"), 0x9C to Triple(.01, 0.0, "°"), 0x9D to Triple(.5, 0.0, "°"), 0xAF to Triple(.01, 0.0, "%"), 0xFC to Triple(.01, 0.0, "kPa"), 0xFD to Triple(.001, 0.0, "kPa"))

    fun monitor(m: Int): String = when (m) {
        in 0x01..0x10 -> "Sonda de oxígeno, banco ${(m - 1) / 4 + 1} sensor ${(m - 1) % 4 + 1}"; in 0x21..0x24 -> "Catalizador, banco ${m - 0x20}"; in 0x31..0x34 -> "EGR, banco ${m - 0x30}"; in 0x35..0x38 -> "Distribución variable, banco ${m - 0x34}"
        in 0x39..0x3D -> "Vapores de combustible (EVAP)"; in 0x41..0x50 -> "Calefactor de sonda, banco ${(m - 0x41) / 4 + 1} sensor ${(m - 0x41) % 4 + 1}"; in 0x61..0x64 -> "Catalizador calefaccionado, banco ${m - 0x60}"; in 0x71..0x74 -> "Aire secundario ${m - 0x70}"
        in 0x81..0x84 -> "Sistema de combustible, banco ${m - 0x80}"; 0x85, 0x86 -> "Presión del turbo, banco ${m - 0x84}"; 0x90, 0x91 -> "Acumulador de NOx, banco ${m - 0x8F}"; 0x98, 0x99 -> "Catalizador de NOx, banco ${m - 0x97}"
        0xA1 -> "Fallas de encendido, general"; in 0xA2..0xAD -> "Fallas de encendido, cilindro ${m - 0xA1}"; 0xB0, 0xB1 -> "Filtro de partículas, banco ${m - 0xAF}"; else -> "Prueba del fabricante %02X".format(m)
    }
    private fun test(m: Int, t: Int) = if (m in 0xA1..0xAD && t == 0x0B) "Promedio de los últimos 10 ciclos" else if (m in 0xA1..0xAD && t == 0x0C) "Último ciclo de conducción" else "Prueba %02X".format(t)

    /** [b]: 46 y luego grupos de 9 bytes: monitor, prueba, escala, valor, mínimo, máximo. */
    fun parse(b: IntArray): List<SelfTest> {
        if (b.isEmpty() || b[0] != 0x46 || (b.size - 1) % 9 != 0) return emptyList()
        return b.drop(1).chunked(9).map { r ->
            val signed = r[2] >= 0x80; val (k, o, u) = U[r[2]] ?: Triple(1.0, 0.0, "")
            fun v(i: Int) = ((r[i] shl 8 or r[i + 1]).let { if (signed && it > 0x7FFF) it - 0x10000 else it }) * k + o
            SelfTest(monitor(r[0]), test(r[0], r[1]), v(3), v(5), v(7), u, (3..8).any { r[it] != 0 })
        }
    }
}

/** Compara dos escaneos. Solo cuenta los módulos leídos en ambos: lo que no se leyó no está "reparado". */
class Comparison(before: Map<String, List<String>>, after: Map<String, List<String>>) {
    private val both = before.keys intersect after.keys
    private fun flat(m: Map<String, List<String>>) = both.flatMap { k -> m.getValue(k).map { k to it } }.toSet()
    val gone = (flat(before) - flat(after)).sortedBy { it.first }
    val new = (flat(after) - flat(before)).sortedBy { it.first }
    val same = (flat(after) intersect flat(before)).sortedBy { it.first }
    val notCompared = ((before.keys union after.keys) - both).sorted()
}
