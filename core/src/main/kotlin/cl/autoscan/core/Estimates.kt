package cl.autoscan.core

/** Cálculos aproximados a partir de sensores. La interfaz siempre los muestra como estimados. */
object Estimates {
    /** g/s de aire: MAF directo o, si no hay, a partir de presión, temperatura, rpm y cilindrada. */
    fun airFlow(v: Map<Int, Double>, displacementL: Double): Double? = v[0x10] ?: run {
        val map = v[0x0B] ?: return null; val rpm = v[0x0C] ?: return null; val iat = v[0x0F] ?: 25.0
        if (displacementL <= 0) null else rpm * map / (iat + 273.15) / 120 * 0.80 * displacementL * 28.97 / 8.314
    }

    fun litersPerHour(v: Map<Int, Double>, c: Car?): Double? {
        v[0x5E]?.let { return it }
        // En diésel la mezcla varía mucho: calcularlo por aire daría un número falso.
        if (c?.diesel == true) return null
        if (v[0x0C] == 0.0) return 0.0
        return airFlow(v, c?.displacementL ?: 0.0)?.let { it * 3600 / 14.7 / 745 }
    }

    fun horsepower(v: Map<Int, Double>, c: Car?): Double? {
        val rpm = v[0x0C] ?: return null
        if (rpm < 1) return 0.0
        val nm = torqueFromEcu(v)
        if (nm != null) return (nm * rpm / 9549 * 1.341).coerceAtLeast(0.0)
        return if (c?.diesel == true) null else airFlow(v, c?.displacementL ?: 0.0)?.let { it * 0.898 * 1.341 }
    }
    private fun torqueFromEcu(v: Map<Int, Double>) = v[0x62]?.let { p -> v[0x63]?.let { it * p / 100 } }
    fun torque(v: Map<Int, Double>, c: Car?): Double? {
        val rpm = v[0x0C] ?: return null
        torqueFromEcu(v)?.let { return it }
        return if (rpm < 400) 0.0 else horsepower(v, c)?.let { it / 1.341 * 9549 / rpm }
    }

    fun derived(v: Map<Int, Double>, c: Car?): Map<Int, Double> = buildMap {
        litersPerHour(v, c)?.let { l -> put(Pids.LPH, l); v[0x0D]?.let { s -> if (s >= 5) put(Pids.L100, (l / s * 100).coerceAtMost(60.0)) } }
        horsepower(v, c)?.let { put(Pids.KW, it) }
        torque(v, c)?.let { put(Pids.NM, it) }
    }
}

/** Cronómetro de aceleración: arranca al moverse e interpola el instante exacto del objetivo. */
class AccelTimer(private val target: Double) {
    enum class State { STOP_FIRST, READY, RUNNING, DONE }
    var state = State.STOP_FIRST; private set
    var elapsed = 0.0; private set
    private var start = 0.0; private var lastT = 0.0; private var lastV = 0.0
    fun update(t: Double, v: Double) {
        when (state) {
            State.STOP_FIRST -> if (v < 0.5) state = State.READY
            State.READY -> if (v >= 0.5) { state = State.RUNNING; start = lastT }
            State.RUNNING -> if (v < 0.5) state = State.READY
            State.DONE -> return
        }
        if (state == State.RUNNING) {
            elapsed = t - start
            if (v >= target) { elapsed = lastT + (t - lastT) * ((target - lastV) / (v - lastV)).coerceIn(0.0, 1.0) - start; state = State.DONE }
        }
        lastT = t; lastV = v
    }
}

class TripStats {
    var km = 0.0; private set
    var liters = 0.0; private set
    var fuelKnown = false; private set
    var maxSpeed = 0.0; private set
    var maxRpm = 0.0; private set
    var seconds = 0.0; private set
    var movingSeconds = 0.0; private set
    private var last = -1.0
    fun add(t: Double, v: Map<Int, Double>) {
        // Un corte de conexión no debe sumar distancia inventada.
        val dt = if (last < 0) 0.0 else (t - last).takeIf { it in 0.0..5.0 } ?: 0.0
        last = t; seconds += dt
        v[0x0D]?.let { km += it * dt / 3600; maxSpeed = maxOf(maxSpeed, it); if (it > 1) movingSeconds += dt }
        v[0x0C]?.let { maxRpm = maxOf(maxRpm, it) }
        v[Pids.LPH]?.let { liters += it * dt / 3600; fuelKnown = true }
    }
    val avgSpeed get() = if (movingSeconds > 0) km / movingSeconds * 3600 else 0.0
    val l100 get() = if (fuelKnown && km >= 0.5) liters / km * 100 else null
}

class AlertLimits(val coolant: Double = 108.0, val minVolt: Double = 12.8, val rpm: Double = 6000.0, val speed: Double = 0.0)
class AlertMonitor {
    private val active = mutableSetOf<String>()
    /** Devuelve solo las alertas nuevas; se rearman cuando el valor vuelve a lo normal. */
    fun check(v: Map<Int, Double>, l: AlertLimits): List<String> {
        val out = mutableListOf<String>()
        fun rule(k: String, on: Boolean, off: Boolean, msg: () -> String) { if (on && active.add(k)) out += msg() else if (off) active.remove(k) }
        v[0x05]?.let { rule("t", it >= l.coolant, it < l.coolant - 4) { "Motor muy caliente: ${it.toInt()} °C. Detente cuando sea seguro." } }
        v[0x0C]?.let { r -> rule("r", l.rpm > 0 && r >= l.rpm, r < l.rpm - 400) { "Revoluciones altas: ${r.toInt()} rpm" }
            v[Pids.VOLT]?.let { rule("v", r > 900 && l.minVolt > it, it > l.minVolt + .3) { "Carga eléctrica baja: %.1f V con el motor encendido".format(java.util.Locale.US, it) } } }
        v[0x0D]?.let { rule("s", l.speed > 0 && it >= l.speed, it < l.speed - 5) { "Límite de velocidad superado: ${it.toInt()} km/h" } }
        return out
    }
}
