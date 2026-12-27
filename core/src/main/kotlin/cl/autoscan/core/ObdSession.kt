package cl.autoscan.core

import java.io.IOException

class ObdException(message: String) : IOException(message)

class DtcReport(val confirmed: List<String>?, val pending: List<String>?, val permanent: List<String>?, val incomplete: Boolean) {
    /** null = el auto no respondió ese servicio; distinto de "sin códigos". */
    fun with(p: List<String>?) = DtcReport(confirmed, pending, p, incomplete)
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

/** null en una prueba = no se pudo comprobar en este auto; distinto de "No". */
class AdapterCheck(val id: String, val protocol: String, val checks: List<Pair<String, Boolean?>>, val msPerRead: Int, val fullScan: Boolean?, val longReplies: Boolean) {
    val rate get() = if (msPerRead <= 0) 0 else 1000 / msPerRead
}

/** Conversación con el ELM327. No es segura entre hilos: quien la usa debe serializar las llamadas. */
class ObdSession(transport: ObdTransport, val log: TechLog = TechLog()) {
    private val t: ObdTransport = LogTransport(transport, log)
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
        if (protocol == 0) protocol = findProtocol()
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

    /** Varios clones no contestan ATDPN: se intenta con el nombre del protocolo y con la forma de la respuesta. */
    private fun findProtocol(): Int {
        fun ask(c: String) = try { t.send(c, 2000) } catch (e: ObdTimeout) { "" }
        ask("ATDPN").filter { it.isLetterOrDigit() }.removePrefix("ATDPN").removePrefix("A").toIntOrNull(16)?.takeIf { it in 1..10 }?.let { return it }
        val n = ask("ATDP").uppercase().replace(" ", "")
        if ("15765" in n || "CAN" in n) return (if ("29/" in n) 7 else 6) + if ("250" in n) 2 else 0
        when { "14230" in n -> return if ("5BAUD" in n) 4 else 5; "9141" in n -> return 3; "VPW" in n -> return 2; "PWM" in n -> return 1 }
        val ok = at("ATH1"); val r = if (ok) runCatching { t.send("0100", 5000) }.getOrDefault("").uppercase().replace(" ", "") else ""
        if (ok) at("ATH0")
        return if (Regex("7E[89A-F]0641").containsMatchIn(r)) 6 else if (Regex("18DAF1[0-9A-F]{2}0641").containsMatchIn(r)) 7 else 0
    }

    private fun at(c: String): Boolean {
        val ok = try { t.send(c, 2000).contains("OK") } catch (e: ObdTimeout) { false }
        if (!ok) limitedAdapter = true
        return ok
    }

    /** Una consulta sin respuesta no cancela el resto: queda como lectura incompleta. Si el adaptador murió, la siguiente lanza AdapterStuck. */
    private fun obd(cmd: String, timeout: Long = 3000) = try { ElmParser.parse(t.send(cmd, timeout), cmd, headers) } catch (e: ObdTimeout) { ElmReply(emptyList(), true, false, "TIMEOUT") }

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

    /** El servicio 0A es nuevo (2010) y opcional; hay clones que se cuelgan con él. Va siempre al final y nunca invalida lo demás. */
    fun readDtcs(permanent: Boolean = true): DtcReport {
        val a = codes(3); val b = codes(7)
        val r = DtcReport(a.first, b.first, null, a.second || b.second)
        return if (permanent) r.with(permanentDtcs()) else r
    }
    /** Queda en true si el adaptador se colgó con 0A: la app deja de pedirlo. */
    var permanentHangs = false
    fun permanentDtcs(): List<String>? {
        if (permanentHangs) return null
        val r = obd("0A", 4000); if (r.error == "TIMEOUT") permanentHangs = true
        val p = r.forMode(0x0A); return if (p.isEmpty() || r.incomplete) null else p.flatMap { Dtc.decode(it.bytes, can) }.distinct()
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

    private fun mode9(pid: Int) = mode9(pid, obd("09%02X".format(pid), 6000))
    private fun mode9(pid: Int, r: ElmReply): List<IntArray> {
        val p = r.forMode(9).filter { it.bytes.size > 3 && it.bytes[1] == pid }
        return if (can == false) p.groupBy { it.ecu }.values.map { g -> g.sortedBy { it.bytes[2] }.flatMap { it.bytes.drop(3) }.toIntArray() }
        else p.map { it.bytes.copyOfRange(3, it.bytes.size) }
    }
    private fun text(b: IntArray) = b.filter { it in 0x20..0x7E }.map { it.toChar() }.joinToString("").trim()

    /** Busca el VIN por todos los caminos de lectura. Los módulos que no son el motor solo se consultan con el motor apagado. Se rinde al primer silencio del adaptador. */
    fun findVin(): String? {
        repeat(2) { val r = obd("0902", 6000); vinIn(r)?.let { return it }; if (r.error == "TIMEOUT") return null }
        if (protocol != 6 && protocol != 8) return null
        val off = 0x0C in supported && runCatching { read(0x0C) }.getOrNull() == 0.0
        val where = listOf(Module("Motor", 0x7E0, 0x7E8)) + if (off) listOf(Module("BCM", 0x745, 0x765), Module("Tablero", 0x743, 0x763), Module("ABS", 0x740, 0x760), Module("BSI", 0x752, 0x652)) else emptyList()
        try {
            for (m in where) {
                if (!target(m)) return null
                flow(m)
                for (c in if (m.tx == 0x7E0) listOf("0902", "22F190", "1A90", "2181") else listOf("22F190", "1A90", "2181")) {
                    val a = ask(m, c)
                    if (a.silent) return null
                    a.ok?.let(::vinIn)?.let { return it }
                    if (!a.any && m.tx != 0x7E0) break // ese módulo no existe en este auto
                }
            }
        } finally { restore() }
        return null
    }
    private fun vinIn(b: IntArray) = Regex("[A-HJ-NPR-Z0-9]{17}").find(b.map { if (it in 0x20..0x7E) it.toChar() else ' ' }.joinToString(""))?.value?.takeIf { Vin.isValid(it) && it[0] != '0' }

    fun vin(): String? = vinIn(obd("0902", 6000))
    private fun vinIn(r: ElmReply): String? = mode9(2, r).map { text(it).uppercase() }.firstOrNull { Vin.isValid(it) }

    fun ecuInfo(): EcuInfo {
        val std = if (0x1C in supported) raw1(0x1C)?.let { STANDARDS[it] ?: "Código $it" } else null
        val fuel = if (0x51 in supported) raw1(0x51)?.let { FUELS[it] } else null
        val cvn = mode9(6).flatMap { b -> b.toList().chunked(4).filter { it.size == 4 }.map { c -> c.joinToString("") { "%02X".format(it) } } }
        return EcuInfo(vin(), mode9(4).flatMap { b -> b.toList().chunked(16).map { text(it.toIntArray()) } }.filter { it.isNotEmpty() }, cvn,
            mode9(0x0A).map(::text).filter { it.isNotEmpty() }, protocolName, adapter, std, fuel, supported.size, if (0xA6 in supported) read(0xA6) else null)
    }
    private fun raw1(pid: Int) = obd("01%02X".format(pid)).forMode(1).firstOrNull { it.bytes.size > 2 && it.bytes[1] == pid }?.bytes?.get(2)

    // --- Autopruebas del motor ---
    /** null = el auto no usa CAN o no informa autopruebas. */
    fun selfTests(): List<SelfTest>? {
        if (can != true) return null
        val ids = mutableSetOf<Int>()
        for (base in listOf(0x00, 0x20, 0x40, 0x60, 0x80, 0xA0)) {
            if (base != 0 && base !in ids) break
            for (p in obd("06%02X".format(base), 4000).forMode(6)) if (p.bytes.size >= 6 && p.bytes[1] == base) ids += Pids.supportedFrom(base, p.bytes.copyOfRange(2, 6))
        }
        val l = ids.filter { it % 32 != 0 }.sorted().flatMap { m -> obd("06%02X".format(m), 4000).forMode(6).filter { it.bytes.size > 1 && it.bytes[1] == m }.flatMap { SelfTests.parse(it.bytes) } }
        return l.ifEmpty { null }
    }

    // --- Escaneo de módulos ---
    private fun tryAt(c: String) = try { t.send(c, 2000).contains("OK") } catch (e: ObdTimeout) { false }
    private fun target(m: Module): Boolean = tryAt("ATSH%03X".format(m.tx)) && tryAt("ATCRA%03X".format(m.rx))
    /** Sin esto el adaptador no pide el resto de una respuesta larga a un módulo que no es el motor. */
    private fun flow(m: Module): Boolean = tryAt("ATFCSH%03X".format(m.tx)) && tryAt("ATFCSD300000") && tryAt("ATFCSM1")
    private fun restore() {
        tryAt("ATFCSM0"); tryAt("ATSH7DF"); tryAt("ATAR")
        val ok = runCatching { obd("0100", 5000).forMode(1).isNotEmpty() }.getOrDefault(false)
        if (!ok) connect()
    }
    private class Answer(val ok: IntArray?, val nrc: Int?, val incomplete: Boolean, val silent: Boolean = false) { val any get() = ok != null || nrc != null }
    private fun ask(m: Module, cmd: String): Answer {
        fun once(): Answer {
            val r = try { ElmParser.parse(t.send(cmd, 6000), cmd, headers) } catch (e: ObdTimeout) { return Answer(null, null, true, true) }
            val sid = cmd.take(2).toInt(16); val p = r.payloads.filter { it.ecu == null || it.ecu == "%03X".format(m.rx) }.map { it.bytes }
            return Answer(p.firstOrNull { it.isNotEmpty() && it[0] == sid + 0x40 }, p.lastOrNull { it.size >= 3 && it[0] == 0x7F && it[1] == sid }?.get(2), r.incomplete)
        }
        val a = once(); return if (a.ok == null && a.nrc == 0x78) { Thread.sleep(300); once() } else a
    }

    private fun readModule(m: Module, kwp: Boolean, long: Boolean): ModuleResult? {
        if (!ask(m, "3E00").any && !(kwp && ask(m, "1081").any)) return null
        var nrc: Int? = null; var cut = false; var special: String? = null
        fun read(kwpOnly: Boolean): List<ModuleCode>? {
            for (c in if (kwpOnly) listOf("1800FF00", "17FF00") else listOf("19020D", "1800FF00", "17FF00")) {
                val a = ask(m, c)
                a.ok?.let { b -> (if (b[0] == 0x59) ModuleCodes.uds(b) else ModuleCodes.kwp(b))?.let { return it }; cut = true }
                if (a.ok == null && a.incomplete) cut = true
                if (a.nrc != null && (nrc == null || a.nrc !in setOf(0x11, 0x12))) nrc = a.nrc
            }
            return null
        }
        var l = read(false)
        // Algunos módulos solo responden en sesión de diagnóstico. No escribe nada y se cierra al terminar.
        if (l == null && !cut) for (s in listOf("1003") + if (kwp) listOf("10C0") else emptyList()) if (ask(m, s).ok != null) { special = s; l = read(s == "10C0"); if (l != null) break }
        if (special != null) ask(m, if (special == "1003") "1001" else "1081")
        return when { l != null -> ModuleResult(m, if (l.isEmpty()) ModuleState.CLEAN else ModuleState.CODES, l)
            cut -> ModuleResult(m, ModuleState.INCOMPLETE, emptyList(), if (long) "La respuesta llegó cortada. Vuelve a escanear." else "Tiene datos, pero este adaptador no recibe respuestas largas de este módulo.")
            else -> ModuleResult(m, ModuleState.REFUSED, emptyList(), nrc?.let(Failures::refusal) ?: "Respondió, pero no entregó sus fallas") }
    }

    /** Pasa a CAN de 11 bits y 500 kbps. false = no hay red CAN en el conector. */
    private fun useCan(): Boolean {
        if (!tryAt("ATSP6")) return false
        protocol = 6; headers = if (tryAt("ATH1")) HeaderMode.CAN11 else HeaderMode.NONE
        return obd("0100", 5000).let { it.error == null && (it.noData || it.payloads.isNotEmpty()) }
    }
    /** Vuelve al protocolo del motor desde cero. Si falla no se pierde lo leído: la lectura siguiente detecta el corte y reconecta. */
    private fun leaveCan() { protocol = 0; headers = HeaderMode.NONE; runCatching { connect() } }

    /** Lee las fallas de todos los módulos que respondan. No borra ni escribe. Exige auto detenido y motor apagado. */
    fun scanModules(make: String, stop: () -> Boolean = { false }, progress: (Int, Int, String) -> Unit = { _, _, _ -> }): FullScan {
        val (list, known) = ModuleMap.forMake(make)
        fun none(why: String) = FullScan(emptyList(), 0, known, false, why)
        // Hay Nissan cuyo motor habla ISO 9141-2 o KWP y que podrían tener los demás módulos en CAN, en el mismo conector.
        val other = protocol in 3..5
        if (other && make.isBlank()) return none("Falta saber qué auto es para buscar el ABS y el airbag. Escribe el VIN y repite el escaneo. Por ahora solo se leyó el motor.")
        if (!(other && ModuleMap.isNissan(make)) && protocol != 6 && protocol != 8) return none(if (protocol == 0) "El adaptador no informó qué protocolo usa el auto, así que solo se leyó el motor." else "Este auto usa $protocolName. El escaneo de módulos funciona con CAN de 11 bits, así que solo se leyó el motor.")
        val rpm = read(0x0C); val v = if (0x0D in supported) read(0x0D) else 0.0
        if (rpm == null || v == null) return none("No se pudo confirmar que el motor esté apagado, así que solo se leyó el motor.")
        if (rpm > 0 || v > 0) return none("Para leer los demás módulos, detén el auto, apaga el motor y deja el contacto puesto.")
        val engine = protocolName
        if (other && !useCan()) { leaveCan(); return none("El motor usa $engine y el adaptador no encontró una red CAN para los demás módulos, así que solo se leyó el motor.") }
        val out = mutableListOf<ModuleResult>(); var tried = 0; var halted = false; val kwp = ModuleMap.usesKwp(make)
        try {
            for ((i, m) in list.withIndex()) {
                if (stop()) { halted = true; break }
                progress(i, list.size, m.name)
                if (!target(m)) return none("Tu adaptador no permite elegir el módulo, así que solo puede leer el motor.")
                val long = flow(m); tried++
                readModule(m, kwp, long)?.let { out += it }
            }
        } finally { if (other) leaveCan() else restore() }
        val note = if (out.isEmpty() && !halted) (if (other) "El motor usa $engine. También se buscaron los demás módulos por CAN y ninguno respondió. Para leer el ABS o el airbag se necesita un escáner compatible con Nissan." else if (ModuleMap.isPsa(make)) "Ningún otro módulo respondió. En muchos Peugeot y Citroën están en los pines 3 y 8 del conector, y este adaptador usa el 6 y el 14." else "Ningún otro módulo respondió a este adaptador.") else ""
        return FullScan(out, tried, known, halted, note)
    }

    /** Mide qué acepta el adaptador y su velocidad real. */
    fun checkAdapter(): AdapterCheck {
        if (runCatching { t.send("ATI", 3000) }.recoverCatching { t.send("ATI", 3000) }.isFailure) throw AdapterStuck()
        val m = Module("Motor", 0x7E0, 0x7E8); val eleven = protocol == 6 || protocol == 8
        var sel = false; var fc = false
        if (eleven) try { sel = target(m) && obd("0100", 4000).forMode(1).isNotEmpty(); fc = sel && flow(m) } finally { restore() }
        val t0 = System.nanoTime(); var n = 0
        repeat(10) { if (runCatching { read(if (0x0C in supported) 0x0C else 0x0D) }.getOrNull() != null) n++ }
        val ms = if (n == 0) 0 else ((System.nanoTime() - t0) / 1_000_000 / 10).toInt().coerceAtLeast(1)
        return AdapterCheck(adapter, protocolName, listOf("Identifica qué módulo responde" to (if (can == true) headers != HeaderMode.NONE else null), "Respuesta rápida" to fast, "Elige el módulo a consultar" to (if (eleven) sel else null), "Recibe respuestas largas de otros módulos" to (if (eleven) fc else null), "Voltaje de la batería" to (runCatching { voltage() }.getOrNull() != null)), ms, if (eleven) sel else null, fc)
    }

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
