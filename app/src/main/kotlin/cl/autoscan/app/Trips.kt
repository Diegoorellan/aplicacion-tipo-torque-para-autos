package cl.autoscan.app

import cl.autoscan.core.Pids
import cl.autoscan.core.TripStats
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Trip(val file: File, val start: Long, val car: String, val demo: Boolean, val km: Double, val seconds: Double, val avg: Double, val max: Double, val maxRpm: Double, val liters: Double?, val l100: Double?)

class TripRecorder(private val dir: File, private val car: String, private val demo: Boolean) {
    val start = System.currentTimeMillis()
    val stats = TripStats()
    private val file = File(dir.apply { mkdirs() }, SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date(start)) + (if (demo) "_DEMO" else "") + ".csv")
    private val out: BufferedWriter = file.bufferedWriter()
    private val t0 = System.nanoTime()
    private var rows = 0
    init { out.write((listOf("segundos") + COLS.map { id -> Pids[id]!!.let { "${it.name} [${it.unit}]".replace(',', ' ') } }).joinToString(",") + "\n") }

    fun row(v: Map<Int, Double>) {
        val t = (System.nanoTime() - t0) / 1e9
        stats.add(t, v)
        out.write((listOf("%.1f".format(Locale.US, t)) + COLS.map { id -> v[id]?.let { "%.${Pids[id]!!.decimals}f".format(Locale.US, it) } ?: "" }).joinToString(",") + "\n")
        // El resumen se actualiza seguido: si el sistema cierra la app, el viaje no se pierde.
        if (++rows % 10 == 0) { out.flush(); meta() }
    }
    private fun meta() = File(file.path + ".json").writeText(JSONObject().put("s", start).put("car", car).put("demo", demo).put("km", stats.km).put("sec", stats.seconds).put("avg", stats.avgSpeed)
        .put("max", stats.maxSpeed).put("rpm", stats.maxRpm).put("l", if (stats.fuelKnown) stats.liters else JSONObject.NULL).put("l100", stats.l100 ?: JSONObject.NULL).toString())
    fun close() { runCatching { out.close(); meta() } }

    companion object {
        val COLS = listOf(0x0D, 0x0C, 0x05, 0x04, 0x11, 0x10, 0x0B, 0x0F, 0x2F, Pids.VOLT, Pids.LPH, Pids.KW)
        fun list(dir: File): List<Trip> = dir.listFiles { f -> f.name.endsWith(".csv.json") }.orEmpty().mapNotNull { f -> runCatching {
            val o = JSONObject(f.readText())
            fun d(k: String) = if (o.isNull(k)) null else o.getDouble(k)
            Trip(File(f.path.removeSuffix(".json")), o.getLong("s"), o.getString("car"), o.getBoolean("demo"), o.getDouble("km"), o.getDouble("sec"), o.getDouble("avg"), o.getDouble("max"), o.getDouble("rpm"), d("l"), d("l100"))
        }.getOrNull() }.sortedByDescending { it.start }
        fun column(f: File, id: Int): List<Float> = runCatching { f.useLines { l -> l.drop(1).mapNotNull { it.split(',').getOrNull(COLS.indexOf(id) + 1)?.toFloatOrNull() }.toList() } }.getOrDefault(emptyList())
    }
}
