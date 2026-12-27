package cl.autoscan.core

import java.io.IOException

class ObdException(message: String) : IOException(message)

class DtcReport(val confirmed: List<String>?, val pending: List<String>?, val permanent: List<String>?, val incomplete: Boolean) {
    /** null = el auto no respondió ese servicio; distinto de "sin códigos". */
    val all get() = (confirmed.orEmpty() + pending.orEmpty() + permanent.orEmpty()).distinct()
}

class Monitor(val name: String, val complete: Boolean)
class Readiness(val mil: Boolean, val count: Int, val diesel: Boolean, val monitors: List<Monitor>)
class FreezeFrame(val code: String?, val values: List<Pair<Pid, Double>>)
class EcuInfo(val vin: String?, val calIds: List<String>, val cvns: List<String>, val names: List<String>, val protocol: String,
              val adapter: String, val standard: String?, val fuel: String?, val supported: Int, val odometerKm: Double?)

sealed class ClearResult {
    data object Ok : ClearResult()
    class Blocked(val why: String) : ClearResult()
    class Failed(val why: String) : ClearResult()
}

/** Conversación con el ELM327. No es segura entre hilos: quien la usa debe serializar las llamadas. */
class ObdSession(private val t: ObdTransport) {
    var adapter = "ELM327"; private set
    var protocol = 0; private set
    var headers = HeaderMode.NONE; private set
    var supported: Set<Int> = emptySet(); private set
    var limitedAdapter = false; private set
    private var fast = false
    val isDemo get() = t.isDemo
    private val can: Boolean? get() = if (protocol == 0) null else protocol >= 6

    fun connect(progress: (String) -> Unit = {}) {
        progress("Iniciando adaptador")
        val id = try { t.send("ATZ", 4000) } catch (e: ObdTimeout) { t.send("ATI", 3000) }
        Regex("(ELM327|OBDII|STN|OBDLink)[^\r\n>]*", RegexOption.IGNORE_CASE).find(id)?.let { adapter = it.value.trim() }
        for (c in listOf("ATE0", "ATL0", "ATS0", "ATH0", "ATAT1", "ATSP0")) at(c)
        progress("Buscando el auto")
        var r = obd("0100", 15000)
        if (r.forMode(1).isEmpty()) for (p in listOf(6, 7, 8, 9, 5, 4, 3)) {
            // Muchos clones fallan en la búsqueda automática pero funcionan si se fija el protocolo.
            progress("Probando protocolo $p"); at("ATSP$p")
            r = obd("0100", 7000)
            if (r.forMode(1).isNotEmpty()) { protocol = p; break }
        }
        if (r.forMode(1).isEmpty()) throw ObdException("El adaptador funciona, pero el auto no responde. Pon el contacto y revisa que esté bien enchufado.")
        if (protocol == 0) protocol = t.send("ATDPN", 2000).filter { it.isLetterOrDigit() }.removePrefix("ATDPN").removePrefix("A").toIntOrNull(16) ?: 0
        if (protocol >= 6 && at("ATH1")) {
            headers = if (protocol == 7 || protocol == 9) HeaderMode.CAN29 else HeaderMode.CAN11
            if (obd("0100", 5000).forMode(1).isEmpty()) { at("ATH0"); headers = HeaderMode.NONE }
        }
        progress("Leyendo sensores disponibles")
        val s = mutableSetOf<Int>()
        for (base in listOf(0x00, 0x20, 0x40, 0x60, 0x80, 0xA0)) {
            if (base != 0 && base !in s) break
            for (p in obd("01%02X".format(base), 5000).forMode(1)) if (p.bytes.size >= 6 && p.bytes[1] == base)
                s += Pids.supportedFrom(base, p.bytes.copyOfRange(2, 6))
        }
        supported = s
        fast = 0x0C in s && runCatching { value(ElmParser.parse(t.send("010C1", 1500), "010C1", headers), 0x0C) }.getOrNull() != null
    }

    private fun at(c: String): Boolean {
        val ok = try { t.send(c, 2000).contains("OK") } catch (e: ObdTimeout) { false }
        if (!ok) limitedAdapter = true
        return ok
    }

    private fun obd(cmd: String, timeout: Long = 3000) = ElmParser.parse(t.send(cmd, timeout), cmd, headers)

    private fun value(r: ElmReply, pid: Int): Double? = r.forMode(1).filter { it.bytes.size > 2 && it.bytes[1] == pid }
        .minByOrNull { it.ecu ?: "" }?.let { Pids[pid]?.decode(it.bytes.copyOfRange(2, it.bytes.size)) }

    fun read(pid: Int): Double? = if (pid == Pids.VOLT) voltage() else (Pids[pid] ?: return null).command.let { c ->
        val cmd = if (fast) c + "1" else c
        value(ElmParser.parse(t.send(cmd, 2500), cmd, headers), pid)
    }

    fun voltage(): Double? = Regex("(\\d{1,2}\\.\\d+)").find(t.send("ATRV", 1500))?.value?.toDoubleOrNull()

    private fun codes(mode: Int): Pair<List<String>?, Boolean> {
        val r = obd("%02X".format(mode), 6000)
        val p = r.forMode(mode)
        return (if (p.isEmpty()) null else p.flatMap { Dtc.decode(it.bytes, can) }.distinct()) to r.incomplete
    }

    fun readDtcs(): DtcReport {
        val a = codes(3); val b = codes(7); val c = codes(0x0A)
        return DtcReport(a.first, b.first, c.first, a.second || b.second || c.second)
    }

    fun readiness(): Readiness? {
        val all = obd("0101").forMode(1).filter { it.bytes.size >= 6 && it.bytes[1] == 1 }
        val b = (all.minByOrNull { it.ecu ?: "" } ?: return null).bytes
        val diesel = b[3] and 8 != 0
        val m = mutableListOf<Monitor>()
        listOf("Fallas de encendido", "Sistema de combustible", "Componentes generales").forEachIndexed { i, n ->
            if (b[3] shr i and 1 == 1) m += Monitor(n, b[3] shr (i + 4) and 1 == 0) }
        val names = if (diesel) listOf("Catalizador de hidrocarburos", "Control de NOx", null, "Presión del turbo", null, "Sensor de gases de escape", "Filtro de partículas", "EGR / distribución variable")
        else listOf("Catalizador", "Catalizador calefaccionado", "Vapores de combustible (EVAP)", "Aire secundario", null, "Sonda de oxígeno", "Calefactor de la sonda", "EGR / distribución variable")
        names.forEachIndexed { i, n -> if (n != null && b[4] shr i and 1 == 1) m += Monitor(n, b[5] shr i and 1 == 0) }
        return Readiness(all.any { it.bytes[2] and 0x80 != 0 }, all.sumOf { it.bytes[2] and 0x7F }, diesel, m)
    }

    /** Lo que declara el propio auto; null si no lo informa. */
    fun isDiesel(): Boolean? = (if (0x51 in supported) raw1(0x51)?.takeIf { it != 0 } else null)?.let { it in setOf(4, 19, 23) } ?: readiness()?.diesel

    fun freezeFrame(): FreezeFrame? {
        val c = obd("020200").forMode(2).firstOrNull { it.bytes.size >= 5 && it.bytes[1] == 2 } ?: return null
        if (c.bytes[3] == 0 && c.bytes[4] == 0) return null
        val vals = listOf(0x0C, 0x0D, 0x05, 0x04, 0x11, 0x0B, 0x10, 0x0F, 0x06, 0x07, 0x0E, 0x2F, 0x42).filter { it in supported }.mapNotNull { id ->
            val pid = Pids[id]!!
            obd("02%02X00".format(id)).forMode(2).firstOrNull { it.bytes.size > 3 && it.bytes[1] == id && (c.ecu == null || it.ecu == c.ecu) }
                ?.let { pid.decode(it.bytes.copyOfRange(3, it.bytes.size)) }?.let { pid to it }
        }
        return FreezeFrame(Dtc.code(c.bytes[3], c.bytes[4]), vals)
    }

    /** Único comando que modifica algo en el auto. Se bloquea si no se confirma que el motor está apagado. */
    fun clearDtcs(): ClearResult {
        val rpm = read(0x0C) ?: return ClearResult.Blocked("No se pudo confirmar que el motor esté apagado. Deja el contacto puesto e intenta otra vez.")
        if (rpm > 0) return ClearResult.Blocked("El motor está encendido. Apágalo y deja solo el contacto puesto.")
        val r = obd("04", 8000)
        return when {
            r.forMode(4).isNotEmpty() && !r.rejected -> ClearResult.Ok
            r.rejected -> ClearResult.Failed("El auto rechazó el borrado. Prueba con el contacto puesto y el motor apagado.")
            else -> ClearResult.Failed("El auto no confirmó el borrado. Vuelve a leer los códigos para comprobarlo.")
        }
    }

    private fun mode9(pid: Int): List<IntArray> {
        val p = obd("09%02X".format(pid), 6000).forMode(9).filter { it.bytes.size > 3 && it.bytes[1] == pid }
        return if (can == false) p.groupBy { it.ecu }.values.map { g -> g.sortedBy { it.bytes[2] }.flatMap { it.bytes.drop(3) }.toIntArray() }
        else p.map { it.bytes.copyOfRange(3, it.bytes.size) }
    }
    private fun text(b: IntArray) = b.filter { it in 0x20..0x7E }.map { it.toChar() }.joinToString("").trim()

    fun vin(): String? = mode9(2).map { text(it).uppercase() }.firstOrNull { Vin.isValid(it) }

    fun ecuInfo(): EcuInfo {
        val std = if (0x1C in supported) raw1(0x1C)?.let { STANDARDS[it] ?: "Código $it" } else null
        val fuel = if (0x51 in supported) raw1(0x51)?.let { FUELS[it] } else null
        val cvn = mode9(6).flatMap { b -> b.toList().chunked(4).filter { it.size == 4 }.map { c -> c.joinToString("") { "%02X".format(it) } } }
        return EcuInfo(vin(), mode9(4).flatMap { b -> b.toList().chunked(16).map { text(it.toIntArray()) } }.filter { it.isNotEmpty() }, cvn,
            mode9(0x0A).map(::text).filter { it.isNotEmpty() }, protocolName, adapter, std, fuel, supported.size, if (0xA6 in supported) read(0xA6) else null)
    }
    private fun raw1(pid: Int) = obd("01%02X".format(pid)).forMode(1).firstOrNull { it.bytes.size > 2 && it.bytes[1] == pid }?.bytes?.get(2)

    val protocolName get() = PROTOCOLS[protocol] ?: "No informado por el adaptador"

    fun console(input: String): String {
        val c = input.filterNot { it.isWhitespace() }.uppercase()
        if (!isReadOnly(c)) throw ObdException("Comando no permitido. La consola solo hace consultas de lectura.")
        return t.send(c, 6000).trim()
    }

    companion object {
        private val AT_READ = setOf("ATI", "AT@1", "ATRV", "ATDP", "ATDPN")
        private val OBD_READ = Regex("0[1235679A]([0-9A-F]{2}){0,6}")
        fun isReadOnly(cmd: String) = cmd in AT_READ || OBD_READ.matches(cmd)
        val PROTOCOLS = mapOf(1 to "SAE J1850 PWM", 2 to "SAE J1850 VPW", 3 to "ISO 9141-2", 4 to "ISO 14230-4 KWP (5 baudios)", 5 to "ISO 14230-4 KWP (rápido)",
            6 to "CAN 11 bits, 500 kbps", 7 to "CAN 29 bits, 500 kbps", 8 to "CAN 11 bits, 250 kbps", 9 to "CAN 29 bits, 250 kbps", 10 to "SAE J1939")
        val STANDARDS = mapOf(1 to "OBD-II (California)", 2 to "OBD (EPA)", 3 to "OBD y OBD-II", 4 to "OBD-I", 5 to "Sin OBD", 6 to "EOBD (Europa)", 7 to "EOBD y OBD-II",
            8 to "EOBD y OBD", 9 to "EOBD, OBD y OBD-II", 10 to "JOBD (Japón)", 11 to "JOBD y OBD-II", 12 to "JOBD y EOBD", 13 to "JOBD, EOBD y OBD-II", 28 to "OBDBr-1 (Brasil)", 29 to "KOBD (Corea)")
        val FUELS = mapOf(1 to "Gasolina", 2 to "Metanol", 3 to "Etanol", 4 to "Diésel", 5 to "GLP", 6 to "GNC", 7 to "Propano", 8 to "Eléctrico", 9 to "Bicombustible (gasolina)",
            10 to "Bicombustible (metanol)", 11 to "Bicombustible (etanol)", 12 to "Bicombustible (GLP)", 13 to "Bicombustible (GNC)", 17 to "Híbrido gasolina", 18 to "Híbrido etanol", 19 to "Híbrido diésel", 20 to "Híbrido eléctrico")
    }
}
