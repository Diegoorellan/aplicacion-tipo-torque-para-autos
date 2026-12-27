package cl.autoscan.core

enum class HeaderMode { NONE, CAN11, CAN29 }

class Payload(val ecu: String?, val bytes: IntArray)

/** [incomplete]: llegó algo que no se pudo armar con seguridad; no equivale a "sin datos". */
class ElmReply(val payloads: List<Payload>, val incomplete: Boolean, val noData: Boolean, val error: String?) {
    fun forMode(mode: Int) = payloads.filter { it.bytes.isNotEmpty() && it.bytes[0] == mode + 0x40 }
    val rejected get() = payloads.any { it.bytes.isNotEmpty() && it.bytes[0] == 0x7F }
}

object ElmParser {
    private val ERRORS = listOf(
        "UNABLETOCONNECT", "BUSINIT:ERROR", "BUSINIT:...ERROR", "BUSERROR", "CANERROR", "DATAERROR", "RXERROR",
        "BUFFERFULL", "STOPPED", "FBERROR", "LVRESET", "BUSBUSY", "ERR",
    )
    private val HEX = Regex("[0-9A-F]+")

    fun parse(raw: String, cmd: String, headers: HeaderMode): ElmReply {
        val echo = cmd.filterNot { it.isWhitespace() }.uppercase()
        var error: String? = null
        var noData = false
        var incomplete = false
        val hex = mutableListOf<String>()
        val segments = mutableListOf<Pair<Int, String>>()
        var declared = -1
        for (l in raw.uppercase().split('\r', '\n', '>')) {
            var s = l.filterNot { it.isWhitespace() || it == '\u0000' }
            s = s.removePrefix("SEARCHING...").removePrefix("BUSINIT:...OK").removePrefix("BUSINIT:OK")
            if (s.isEmpty() || s == echo || s == "OK" || s == "?") continue
            if (s.contains("NODATA")) { noData = true; continue }
            val err = ERRORS.firstOrNull { s.contains(it) }
            if (err != null) { error = err; incomplete = true; continue }
            if (headers == HeaderMode.NONE && s.length > 2 && s[1] == ':') {
                segments += s[0].digitToInt(16) to s.substring(2)
            } else if (headers == HeaderMode.NONE && s.length == 3 && HEX.matches(s)) {
                declared = s.toInt(16)
            } else if (HEX.matches(s)) hex += s else incomplete = true
        }
        val out = mutableListOf<Payload>()
        if (headers == HeaderMode.NONE) {
            for (h in hex) if (h.length % 2 == 0) out += Payload(null, bytes(h)) else incomplete = true
            // Se anunció una respuesta larga y no llegó ninguna trama: está cortada, no vacía.
            if (declared > 0 && segments.isEmpty()) incomplete = true
            if (segments.isNotEmpty()) {
                // Sin encabezados no se sabe de qué ECU viene cada trama: solo se acepta una secuencia única y ordenada.
                val ordered = segments.withIndex().all { (i, s) -> s.first == i % 16 }
                val data = segments.joinToString("") { it.second }
                if (ordered && declared > 0 && data.length % 2 == 0 && data.length / 2 >= declared)
                    out += Payload(null, bytes(data).copyOf(declared))
                else incomplete = true
            }
        } else {
            val idLen = if (headers == HeaderMode.CAN11) 3 else 8
            class Multi(val len: Int, val data: MutableList<Int>, var next: Int)
            val open = linkedMapOf<String, Multi>()
            for (h in hex) {
                if (h.length < idLen + 4 || (h.length - idLen) % 2 != 0) { incomplete = true; continue }
                val id = h.substring(0, idLen)
                val b = bytes(h.substring(idLen))
                when (b[0] shr 4) {
                    0 -> {
                        val n = b[0] and 0xF
                        if (n == 0 || b.size < n + 1) incomplete = true else out += Payload(id, b.copyOfRange(1, n + 1))
                    }
                    1 -> {
                        if (open.containsKey(id)) incomplete = true
                        open[id] = Multi(((b[0] and 0xF) shl 8) or b[1], b.drop(2).toMutableList(), 1)
                    }
                    2 -> {
                        val m = open[id]
                        if (m == null || m.next != (b[0] and 0xF)) { incomplete = true; open.remove(id); continue }
                        m.data += b.drop(1)
                        m.next = (m.next + 1) % 16
                        if (m.data.size >= m.len) {
                            out += Payload(id, m.data.take(m.len).toIntArray()); open.remove(id)
                        }
                    }
                    else -> incomplete = true
                }
            }
            if (open.isNotEmpty()) incomplete = true
        }
        return ElmReply(out, incomplete, noData, error)
    }

    fun bytes(h: String) = IntArray(h.length / 2) { h.substring(it * 2, it * 2 + 2).toInt(16) }
}
