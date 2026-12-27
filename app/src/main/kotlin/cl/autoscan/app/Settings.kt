package cl.autoscan.app

import android.content.Context
import cl.autoscan.core.AlertLimits
import cl.autoscan.core.Pids

data class Settings(
    val theme: String = "petroleo", val tiles: List<Int> = DEFAULT_TILES, val target: Target? = null, val host: String = "192.168.0.10", val port: Int = 35000,
    val coolant: Int = 108, val minVolt: Double = 12.8, val rpm: Int = 6000, val speed: Int = 0, val alerts: Boolean = true,
) {
    val limits get() = AlertLimits(coolant.toDouble(), minVolt, rpm.toDouble(), speed.toDouble())
    companion object { val DEFAULT_TILES = listOf(0x05, Pids.VOLT, Pids.L100, 0x04, 0x2F, Pids.KW) }
}

class SettingsStore(ctx: Context) {
    private val p = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
    fun load() = Settings().let { d -> Settings(p.getString("theme", d.theme)!!, p.getString("tiles", null)?.split(',')?.mapNotNull { it.toIntOrNull() } ?: d.tiles, Target.load(p.getString("target", null)),
        p.getString("host", d.host)!!, p.getInt("port", d.port), p.getInt("coolant", d.coolant), p.getFloat("volt", d.minVolt.toFloat()).toDouble(), p.getInt("rpm", d.rpm), p.getInt("speed", d.speed), p.getBoolean("alerts", d.alerts)) }
    fun save(s: Settings) = p.edit().putString("theme", s.theme).putString("tiles", s.tiles.joinToString(",")).putString("target", s.target?.save()).putString("host", s.host).putInt("port", s.port)
        .putInt("coolant", s.coolant).putFloat("volt", s.minVolt.toFloat()).putInt("rpm", s.rpm).putInt("speed", s.speed).putBoolean("alerts", s.alerts).apply()
}
