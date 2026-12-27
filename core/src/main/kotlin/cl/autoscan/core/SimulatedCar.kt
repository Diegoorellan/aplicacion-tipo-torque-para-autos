package cl.autoscan.core

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/** ELM327 y auto simulados. [clone] imita un adaptador barato: rechaza comandos y no tiene respuesta rápida. */
class SimulatedCar(
    private val clone: Boolean = false, private val vin: String? = "1HGCM82633A004352", private val twoEcus: Boolean = true,
    private val latencyMs: Long = 0, private val diesel: Boolean = false, private val fuelPid: Boolean = true, private val vinBy: String = "7DF:0902", private val seconds: () -> Double = { System.nanoTime() / 1e9 },
) : ObdTransport {
    override val isDemo = true
    var engineOn = true
    var confirmed = listOf("P0301", "P0420"); var pending = listOf("P0171"); var permanent = listOf("P0420")
    var broken = false
    var rpmSilent = false
    private var headers = false
    private var tx = 0x7DF; private var rx = 0; private var flow = false; private var extended = false
    /** Módulos simulados con direcciones Nissan: respuestas UDS, KWP, larga, con sesión y sin permiso. */
    private fun module(body: String): String {
        val r: List<Int>? = if (vin != null && vinBy == "%03X:%s".format(tx, body)) (body.chunked(2).map { it.toInt(16) }.let { listOf(it[0] + 0x40) + it.drop(1) } + vin.map { it.code }) else when (tx) {
            0x740 -> when (body) { "3E00" -> listOf(0x7E, 0); "19020D" -> listOf(0x59, 2, 0xFF, 0x40, 0x35, 0x13, 0x09, 0x40, 0x40, 0x1F, 0x08); else -> null }
            0x742 -> when { body == "1003" -> { extended = true; listOf(0x50, 3, 0, 0x32, 1, 0xF4) }; body == "1001" -> { extended = false; listOf(0x50, 1, 0, 0x32, 1, 0xF4) }; body == "3E00" -> listOf(0x7E, 0); body == "19020D" && extended -> listOf(0x59, 2, 0xFF); else -> listOf(0x7F, body.take(2).toInt(16), if (body == "19020D") 0x7F else 0x11) }
            0x745 -> when (body) { "1800FF00" -> listOf(0x58, 1, 0xD0, 0x00, 0x20); else -> listOf(0x7F, body.take(2).toInt(16), 0x11) }
            0x743 -> when (body) { "3E00" -> listOf(0x7E, 0); "19020D" -> listOf(0x59, 2, 0xFF); else -> null }
            0x752 -> listOf(0x7F, body.take(2).toInt(16), if (body == "3E00") 0x12 else 0x33)
            0x7E0 -> if (body == "0100") listOf(0x41, 0) + data(0)!! else null
            else -> null
        }
        if (r == null || rx == 0) return "NO DATA\r\r"
        val f = frames("%03X".format(rx), r)
        return (if (r.size > 7 && !flow) f.split('\r').take(if (headers) 1 else 2).joinToString("\r") + "\r" else f) + "\r"
    }
    private val t0 = seconds()

    override fun close() {}

    private fun speed(t: Double): Double {
        val c = t % 80
        return when { c < 6 -> 0.0; c < 20 -> 100 * (1 - (1 - (c - 6) / 14).let { it * it }); c < 50 -> 100 + 8 * sin(c / 3); c < 62 -> 100 * (62 - c) / 12; else -> 25 * max(0.0, sin((c - 62) / 18 * PI)) }
    }

    fun value(pid: Int): Double {
        val t = seconds() - t0
        val v = if (engineOn) speed(t) else 0.0
        val acc = if (engineOn) speed(t + .5) - speed(t - .5) else 0.0
        val gear = when { v < 18 -> 135.0; v < 38 -> 78.0; v < 62 -> 52.0; v < 88 -> 38.0; else -> 26.0 }
        val rpm = if (!engineOn) 0.0 else max(780 + 25 * sin(t * 2), v * gear)
        val load = if (engineOn) (22 + v / 6 + acc * 6).coerceIn(8.0, 98.0) else 0.0
        return when (pid) {
            0x0C -> rpm; 0x0D -> v; 0x04 -> load; 0x05 -> if (engineOn) minOf(91.0, 62 + t / 4) + sin(t / 9) else 60.0
            0x11 -> if (engineOn) (12 + acc * 6 + v / 8).coerceIn(10.0, 95.0) else 10.0
            0x0B -> if (engineOn) 28 + load * .7 else 95.0; 0x0F -> 24.0; 0x10 -> rpm * load / 100 * 0.0225
            0x06 -> 4 + 3 * sin(t); 0x07 -> 11.7; 0x0E -> 14 + 8 * sin(t / 4); 0x14 -> .45 + .4 * sin(t * 6); 0x15 -> .62 + .2 * sin(t * 4)
            0x1F -> if (engineOn) t else 0.0; 0x21 -> 214.0; 0x2F -> 63.0; 0x31 -> 1480.0; 0x33 -> 95.0; 0x42 -> if (engineOn) 14.1 + .1 * sin(t) else 12.5
            0x46 -> 19.0; 0x5C -> if (engineOn) minOf(96.0, 55 + t / 5) else 55.0; 0x30 -> 41.0; 0xA6 -> 128430.4 + t / 60
            else -> 0.0
        }
    }

    private val support = setOf(1, 4, 5, 6, 7, 0x0B, 0x0C, 0x0D, 0x0E, 0x0F, 0x10, 0x11, 0x14, 0x15, 0x1C, 0x1F, 0x20, 0x21, 0x2F, 0x30, 0x31, 0x33, 0x40, 0x42, 0x46, 0x51, 0x5C, 0x60, 0x80, 0xA0, 0xA6) - (if (fuelPid) emptySet() else setOf(0x51))

    private fun data(pid: Int): List<Int>? {
        if (pid % 32 == 0 && (pid == 0 || pid in support)) return (0..3).map { b -> (0..7).fold(0) { a, i -> a shl 1 or (if (pid + b * 8 + i + 1 in support) 1 else 0) } }
        if (pid !in support || pid == 0x0C && rpmSilent) return null
        val x = value(pid)
        fun b(v: Double) = listOf(v.toInt().coerceIn(0, 255))
        fun w(v: Double) = v.toInt().coerceIn(0, 65535).let { listOf(it shr 8, it and 255) }
        return when (pid) {
            1 -> listOf((if (confirmed.isEmpty()) 0 else 0x80) or confirmed.size, if (diesel) 0x0F else 0x07, 0xE5, if (confirmed.isEmpty()) 0xE5 else 0x01)
            0x04, 0x11, 0x2F -> b(x * 2.55); 0x05, 0x0F, 0x46, 0x5C -> b(x + 40); 0x06, 0x07 -> b(x * 1.28 + 128)
            0x0C -> w(x * 4); 0x0E -> b((x + 64) * 2); 0x10 -> w(x * 100); 0x14, 0x15 -> b(x * 200) + 255
            0x1C -> listOf(7); 0x51 -> listOf(if (diesel) 4 else 1); 0x1F, 0x21, 0x31 -> w(x); 0x42 -> w(x * 1000)
            0xA6 -> (x * 10).toLong().let { v -> listOf(24, 16, 8, 0).map { (v shr it and 255).toInt() } }
            else -> b(x)
        }
    }

    private val tests = mapOf(0x01 to listOf(1, 0x0A, 0x0C80, 0, 0x1000), 0x21 to listOf(0x80, 0x20, 0x00F0, 0, 0x00C0), 0xA2 to listOf(0x0B, 0x24, 37, 0, 20), 0xA3 to listOf(0x0B, 0x24, 0, 0, 20), 0xA4 to listOf(0x0B, 0x24, 1, 0, 20), 0xA5 to listOf(0x0B, 0x24, 0, 0, 20))
    private fun selfTest(m: Int): List<Int>? {
        val ids = tests.keys + setOf(0x20, 0x40, 0x60, 0x80, 0xA0)
        if (m % 32 == 0) return listOf(0x46, m) + (0..3).map { b -> (0..7).fold(0) { a, i -> a shl 1 or (if (m + b * 8 + i + 1 in ids) 1 else 0) } }
        return tests[m]?.let { (t, u, v, lo, hi) -> listOf(0x46, m, t, u) + listOf(v, lo, hi).flatMap { listOf(it shr 8, it and 255) } }
    }

    private fun dtcs(mode: Int, l: List<String>) = listOf(mode + 0x40, l.size) + l.flatMap {
        listOf("PCBU".indexOf(it[0]) shl 6 or (it[1].digitToInt() shl 4) or it[2].digitToInt(16), it.substring(3).toInt(16)) }

    private fun frames(id: String, d: List<Int>): String {
        fun hex(l: List<Int>) = l.joinToString("") { "%02X".format(it) }
        if (!headers) return if (d.size <= 7) hex(d) + "\r" else "%03X\r0:%s\r".format(d.size, hex(d.take(6))) +
            d.drop(6).chunked(7).mapIndexed { i, c -> "%X:%s\r".format((i + 1) % 16, hex(c + List(7 - c.size) { 0 })) }.joinToString("")
        return if (d.size <= 7) id + "%02X".format(d.size) + hex(d) + "\r" else id + "%04X".format(0x1000 or d.size) + hex(d.take(6)) + "\r" +
            d.drop(6).chunked(7).mapIndexed { i, c -> id + "%02X".format(0x20 or (i + 1) % 16) + hex(c + List(7 - c.size) { 0 }) + "\r" }.joinToString("")
    }

    override fun send(cmd: String, timeoutMs: Long): String {
        if (broken) throw java.io.IOException("Conexión perdida")
        if (latencyMs > 0) Thread.sleep(latencyMs)
        if (cmd.startsWith("AT")) return when {
            cmd == "ATZ" || cmd == "ATI" -> { if (cmd == "ATZ") { tx = 0x7DF; rx = 0; flow = false; headers = false }; if (clone) "\r\rELM327 v2.1\r\r" else "\r\rELM327 v1.5\r\r" }
            cmd == "ATRV" -> "%.1fV\r\r".format(java.util.Locale.US, if (engineOn) 14.1 else 12.4)
            cmd == "ATDPN" -> "A6\r\r"; cmd == "ATDP" -> "AUTO, ISO 15765-4 (CAN 11/500)\r\r"
            cmd == "ATAT1" && clone -> "?\r\r"
            cmd == "ATH1" -> { if (clone) "?\r\r" else { headers = true; "OK\r\r" } }
            cmd.startsWith("ATSH") -> { tx = cmd.drop(4).toInt(16); if (tx == 0x7DF) rx = 0; extended = false; "OK\r\r" }
            cmd.startsWith("ATCRA") -> { rx = cmd.drop(5).toIntOrNull(16) ?: 0; "OK\r\r" }
            cmd == "ATAR" -> { rx = 0; "OK\r\r" }
            cmd.startsWith("ATFC") -> if (clone) "?\r\r" else { if (cmd.startsWith("ATFCSM")) flow = cmd.endsWith("1"); "OK\r\r" }
            cmd == "ATH0" -> { headers = false; "OK\r\r" }
            else -> "OK\r\r"
        }
        val body = if (cmd.length % 2 == 1) { if (clone) return "?\r\r"; cmd.dropLast(1) } else cmd
        if (tx != 0x7DF) return module(body)
        val mode = body.take(2).toInt(16)
        val pid = body.drop(2).take(2).takeIf { it.length == 2 }?.toInt(16) ?: 0
        fun str(s: String, n: Int) = List(n - s.length) { 0 } + s.map { it.code }
        val r: List<Int>? = when (mode) {
            1 -> data(pid)?.let { listOf(0x41, pid) + it }
            2 -> if (confirmed.isEmpty()) null else if (pid == 2) listOf(0x42, 2, 0) + dtcs(3, confirmed.take(1)).drop(2) else data(pid)?.let { listOf(0x42, pid, 0) + it }
            3 -> dtcs(3, confirmed); 7 -> dtcs(7, pending); 10 -> dtcs(10, permanent)
            4 -> if (engineOn) listOf(0x7F, 4, 0x22) else { confirmed = emptyList(); pending = emptyList(); listOf(0x44) }
            6 -> selfTest(pid)
            9 -> when (pid) { 2 -> vin?.takeIf { vinBy == "7DF:0902" }?.let { listOf(0x49, 2, 1) + str(it, 17) }; 4 -> listOf(0x49, 4, 1) + "DEMO-CAL-2003".map { it.code } + List(3) { 0 }
                6 -> listOf(0x49, 6, 1, 0x1A, 0x2B, 0x3C, 0x4D); 0x0A -> listOf(0x49, 0x0A, 1) + "ECM-Motor (demo)".map { it.code } + List(4) { 0 }; else -> null }
            else -> null
        }
        val second = if (!twoEcus) null else when { mode == 3 -> listOf(0x43, 0); mode == 1 && pid == 0 -> listOf(0x41, 0, 0x80, 0, 0, 0); else -> null }
        val out = (r?.let { frames("7E8", it) } ?: "") + (second?.let { frames("7E9", it) } ?: "")
        return (out.ifEmpty { "NO DATA\r" }) + "\r"
    }
}
