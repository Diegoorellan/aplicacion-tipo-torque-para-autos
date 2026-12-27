package cl.autoscan.app

import android.content.Context
import cl.autoscan.core.AlertLimits
import cl.autoscan.core.Pids

data class Settings(
    val theme: String = "grafito", val tiles: List<Int> = DEFAULT_TILES, val target: Target? = null, val host: String = "192.168.0.10", val port: Int = 35000,
    val coolant: Int = 108, val minVolt: Double = 12.8, val rpm: Int = 6000, val speed: Int = 0, val alerts: Boolean = true, val view: Int = 0, val skipPermanent: Boolean = false, val vinOnline: Boolean? = null, val graph: List<Int> = listOf(0x0C, 0x04, 0x0B, 0x05),
) {
    val limits get() = AlertLimits(coolant.toDouble(), minVolt, rpm.toDouble(), speed.toDouble())
    companion object { val DEFAULT_TILES = listOf(0x05, Pids.VOLT, 0x04, 0x11, 0x0B, 0x10, 0x0F, 0x06, 0x07, 0x0E, 0x2F, Pids.L100); val OLD_TILES = listOf(0x05, Pids.VOLT, Pids.L100, 0x04, 0x2F, Pids.KW) }
}

class SettingsStore(ctx: Context) {
    private val p = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
    fun load() = Settings().let { d -> Settings(p.getString("tema2", d.theme)!!, p.getString("tiles", null)?.split(',')?.mapNotNull { it.toIntOrNull() }?.takeIf { it != Settings.OLD_TILES } ?: d.tiles, Target.load(p.getString("target", null)),
        p.getString("host", d.host)!!, p.getInt("port", d.port), p.getInt("coolant", d.coolant), p.getFloat("volt", d.minVolt.toFloat()).toDouble(), p.getInt("rpm", d.rpm), p.getInt("speed", d.speed), p.getBoolean("alerts", d.alerts), p.getInt("view", 0).coerceIn(0, 2), p.getBoolean("skip0a", false), if (p.contains("vinnet")) p.getBoolean("vinnet", false) else null, p.getString("graph", null)?.split(',')?.mapNotNull { it.toIntOrNull() } ?: d.graph) }
    fun save(s: Settings) = p.edit().putString("tema2", s.theme).putString("tiles", s.tiles.joinToString(",")).putString("target", s.target?.save()).putString("host", s.host).putInt("port", s.port)
        .putInt("coolant", s.coolant).putFloat("volt", s.minVolt.toFloat()).putInt("rpm", s.rpm).putInt("speed", s.speed).putBoolean("alerts", s.alerts).putInt("view", s.view).putBoolean("skip0a", s.skipPermanent).apply { s.vinOnline?.let { putBoolean("vinnet", it) } }.putString("graph", s.graph.joinToString(",")).apply()
}
