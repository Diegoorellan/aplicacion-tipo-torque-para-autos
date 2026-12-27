package cl.autoscan.core

class Pid(
    val id: Int, val name: String, val short: String, val unit: String,
    val min: Double, val max: Double, val decimals: Int, val size: Int,
    private val f: (IntArray) -> Double,
) {
    fun decode(data: IntArray): Double? = if (data.size < size) null else f(data)
    val command = "01%02X".format(id)
}

object Pids {
    private fun w(b: IntArray) = (b[0] * 256 + b[1]).toDouble()
    private fun pct(b: IntArray) = b[0] * 100.0 / 255
    private fun temp(b: IntArray) = b[0] - 40.0
    private fun trim(b: IntArray) = (b[0] - 128) * 100.0 / 128

    /** Valores que la app calcula: no son PID del auto. */
    const val VOLT = 0x1000
    const val LPH = 0x1001
    const val L100 = 0x1002
    const val KW = 0x1003
    const val NM = 0x1004

    val all: List<Pid> = buildList {
        fun p(id: Int, n: String, s: String, u: String, min: Double, max: Double, d: Int, size: Int, f: (IntArray) -> Double) =
            add(Pid(id, n, s, u, min, max, d, size, f))
        p(0x0C, "Revoluciones del motor", "RPM", "rpm", 0.0, 8000.0, 0, 2) { w(it) / 4 }
        p(0x0D, "Velocidad", "Velocidad", "km/h", 0.0, 240.0, 0, 1) { it[0].toDouble() }
        p(0x05, "Temperatura del refrigerante", "Refrigerante", "°C", -40.0, 140.0, 0, 1, ::temp)
        p(0x04, "Carga del motor", "Carga", "%", 0.0, 100.0, 0, 1, ::pct)
        p(0x11, "Posición del acelerador", "Acelerador", "%", 0.0, 100.0, 0, 1, ::pct)
        p(0x2F, "Nivel de combustible", "Combustible", "%", 0.0, 100.0, 0, 1, ::pct)
        p(0x0F, "Temperatura del aire de admisión", "Aire admisión", "°C", -40.0, 100.0, 0, 1, ::temp)
        p(0x5C, "Temperatura del aceite", "Aceite", "°C", -40.0, 160.0, 0, 1, ::temp)
        p(0x0B, "Presión del múltiple de admisión", "Múltiple", "kPa", 0.0, 255.0, 0, 1) { it[0].toDouble() }
        p(0x10, "Flujo de aire (MAF)", "Flujo de aire", "g/s", 0.0, 300.0, 1, 2) { w(it) / 100 }
        p(0x0E, "Avance del encendido", "Avance", "°", -64.0, 64.0, 1, 1) { it[0] / 2.0 - 64 }
        p(0x06, "Ajuste corto de combustible, banco 1", "Ajuste corto B1", "%", -100.0, 100.0, 1, 1, ::trim)
        p(0x07, "Ajuste largo de combustible, banco 1", "Ajuste largo B1", "%", -100.0, 100.0, 1, 1, ::trim)
        p(0x08, "Ajuste corto de combustible, banco 2", "Ajuste corto B2", "%", -100.0, 100.0, 1, 1, ::trim)
        p(0x09, "Ajuste largo de combustible, banco 2", "Ajuste largo B2", "%", -100.0, 100.0, 1, 1, ::trim)
        p(0x0A, "Presión de combustible", "Presión comb.", "kPa", 0.0, 765.0, 0, 1) { it[0] * 3.0 }
        for (i in 0..7) p(0x14 + i, "Sonda de oxígeno ${i + 1}, voltaje", "O₂ sonda ${i + 1}", "V", 0.0, 1.3, 2, 2) { it[0] / 200.0 }
        p(0x1F, "Tiempo con el motor encendido", "Motor encendido", "s", 0.0, 65535.0, 0, 2, ::w)
        p(0x21, "Distancia con la luz de falla encendida", "Km con falla", "km", 0.0, 65535.0, 0, 2, ::w)
        p(0x22, "Presión del riel (relativa al vacío)", "Riel", "kPa", 0.0, 5177.0, 0, 2) { w(it) * 0.079 }
        p(0x23, "Presión del riel (inyección directa)", "Riel directa", "kPa", 0.0, 655350.0, 0, 2) { w(it) * 10 }
        for (i in 0..7) p(0x24 + i, "Sonda de oxígeno ${i + 1}, lambda", "Lambda ${i + 1}", "λ", 0.0, 2.0, 3, 4) { w(it) * 2 / 65536 }
        p(0x2C, "EGR solicitada", "EGR", "%", 0.0, 100.0, 0, 1, ::pct)
        p(0x2D, "Error de EGR", "Error EGR", "%", -100.0, 100.0, 0, 1, ::trim)
        p(0x2E, "Purga evaporativa solicitada", "Purga EVAP", "%", 0.0, 100.0, 0, 1, ::pct)
        p(0x30, "Calentamientos desde el último borrado", "Calentamientos", "", 0.0, 255.0, 0, 1) { it[0].toDouble() }
        p(0x31, "Distancia desde el último borrado", "Km desde borrado", "km", 0.0, 65535.0, 0, 2, ::w)
        p(0x33, "Presión barométrica", "Barométrica", "kPa", 0.0, 255.0, 0, 1) { it[0].toDouble() }
        val cat = listOf("banco 1, sensor 1", "banco 2, sensor 1", "banco 1, sensor 2", "banco 2, sensor 2")
        for (i in 0..3) p(0x3C + i, "Temperatura del catalizador, ${cat[i]}", "Catalizador ${i + 1}", "°C", -40.0, 1100.0, 0, 2) { w(it) / 10 - 40 }
        p(0x42, "Voltaje del módulo de control", "Voltaje ECU", "V", 0.0, 18.0, 1, 2) { w(it) / 1000 }
        p(0x43, "Carga absoluta", "Carga abs.", "%", 0.0, 400.0, 0, 2) { w(it) * 100 / 255 }
        p(0x44, "Lambda solicitada", "Lambda pedida", "λ", 0.0, 2.0, 3, 2) { w(it) * 2 / 65536 }
        p(0x45, "Acelerador, posición relativa", "Acel. relativo", "%", 0.0, 100.0, 0, 1, ::pct)
        p(0x46, "Temperatura exterior", "Exterior", "°C", -40.0, 60.0, 0, 1, ::temp)
        p(0x47, "Acelerador, posición B", "Acelerador B", "%", 0.0, 100.0, 0, 1, ::pct)
        p(0x49, "Pedal del acelerador D", "Pedal D", "%", 0.0, 100.0, 0, 1, ::pct)
        p(0x4A, "Pedal del acelerador E", "Pedal E", "%", 0.0, 100.0, 0, 1, ::pct)
        p(0x4C, "Mariposa solicitada", "Mariposa pedida", "%", 0.0, 100.0, 0, 1, ::pct)
        p(0x4D, "Tiempo con la luz de falla encendida", "Tiempo con falla", "min", 0.0, 65535.0, 0, 2, ::w)
        p(0x4E, "Tiempo desde el último borrado", "Tiempo desde borrado", "min", 0.0, 65535.0, 0, 2, ::w)
        p(0x52, "Porcentaje de etanol", "Etanol", "%", 0.0, 100.0, 0, 1, ::pct)
        p(0x59, "Presión absoluta del riel", "Riel abs.", "kPa", 0.0, 655350.0, 0, 2) { w(it) * 10 }
        p(0x5A, "Pedal del acelerador, relativo", "Pedal relativo", "%", 0.0, 100.0, 0, 1, ::pct)
        p(0x5B, "Batería híbrida restante", "Batería híbrida", "%", 0.0, 100.0, 0, 1, ::pct)
        p(0x5D, "Momento de inyección", "Inyección", "°", -210.0, 302.0, 1, 2) { w(it) / 128 - 210 }
        p(0x5E, "Consumo informado por el motor", "Consumo ECU", "L/h", 0.0, 60.0, 1, 2) { w(it) / 20 }
        p(0x61, "Torque solicitado", "Torque pedido", "%", -125.0, 130.0, 0, 1) { it[0] - 125.0 }
        p(0x62, "Torque real del motor", "Torque real", "%", -125.0, 130.0, 0, 1) { it[0] - 125.0 }
        p(0x63, "Torque de referencia del motor", "Torque ref.", "Nm", 0.0, 2000.0, 0, 2, ::w)
        p(0xA6, "Odómetro", "Odómetro", "km", 0.0, 999999.0, 0, 4) {
            (it[0].toLong() * 16777216 + it[1] * 65536L + it[2] * 256L + it[3]) / 10.0
        }
        val none: (IntArray) -> Double = { 0.0 }
        p(VOLT, "Voltaje de la batería (adaptador)", "Batería", "V", 8.0, 16.0, 1, 0, none)
        p(LPH, "Consumo por hora (estimado)", "Consumo est.", "L/h", 0.0, 30.0, 1, 0, none)
        p(L100, "Consumo instantáneo (estimado)", "Consumo est.", "L/100", 0.0, 30.0, 1, 0, none)
        p(KW, "Potencia del motor (estimada)", "Potencia est.", "hp", 0.0, 300.0, 0, 0, none)
        p(NM, "Torque del motor (estimado)", "Torque est.", "Nm", 0.0, 500.0, 0, 0, none)
    }
    private val map = all.associateBy { it.id }
    operator fun get(id: Int) = map[id]
    fun supportedFrom(base: Int, d: IntArray): Set<Int> =
        (0 until minOf(32, d.size * 8)).filter { d[it / 8] shr (7 - it % 8) and 1 == 1 }.map { base + it + 1 }.toSet()
}
