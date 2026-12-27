package cl.autoscan.core

/** Dirección de diagnóstico de un módulo. [sure] = contrastada con una fuente técnica pública. */
class Module(val name: String, val tx: Int, val rx: Int, val sure: Boolean = true) {
    val label get() = if (sure) name else "$name (probable)"
    val address get() = "%03X".format(tx)
}

enum class CodeState(val label: String) { ACTIVE("Activa"), PENDING("Pendiente"), STORED("Guardada"), UNKNOWN("Registrada") }
class ModuleCode(val code: String, val failure: Int?, val state: CodeState) {
    /** C0035-11: el sufijo es el tipo de falla. */
    val full get() = if (failure == null || failure == 0) code else "%s-%02X".format(code, failure)
    val failureText get() = failure?.let(Failures::text)
}
enum class ModuleState { CLEAN, CODES, REFUSED, INCOMPLETE }
class ModuleResult(val module: Module, val state: ModuleState, val codes: List<ModuleCode>, val note: String = "")
class FullScan(val modules: List<ModuleResult>, val tried: Int, val brandKnown: Boolean, val stopped: Boolean, val note: String = "")

object ModuleMap {
    private fun of(offset: Int, vararg m: Triple<String, Int, Boolean>) = m.map { Module(it.first, it.second, it.second + offset, it.third) }
    private infix fun String.at(a: Int) = Triple(this, a, true)
    private infix fun String.maybe(a: Int) = Triple(this, a, false)
    private val GEARBOX = Module("Caja automática", 0x7E1, 0x7E9)

    // Fuentes: opendbc (comma.ai), OVMS y arduino-psa-diag. Solo son direcciones, no código.
    private val nissan = of(0x20, "Frenos ABS / estabilidad" at 0x740, "Dirección asistida" at 0x742, "Tablero" at 0x743, "Carrocería (BCM)" at 0x745, "Airbag" maybe 0x752, "Climatizador" maybe 0x744, "Distribución eléctrica (IPDM)" maybe 0x74D, "Cámara delantera" at 0x707)
    private val renault = nissan.map { Module(it.name, it.tx, it.rx, false) }
    private val psa = listOf(Triple("Frenos ABS / estabilidad", 0x6AD, 0x68D), Triple("Airbag", 0x744, 0x644), Triple("Caja automática", 0x6A9, 0x689), Triple("Motor (diagnóstico de marca)", 0x6A8, 0x688), Triple("Caja de servicio inteligente (BSI)", 0x752, 0x652),
        Triple("Dirección asistida", 0x6B5, 0x695), Triple("Tablero", 0x75F, 0x65F), Triple("Climatizador", 0x76D, 0x66D), Triple("Mandos del volante", 0x742, 0x642), Triple("Pantalla y telemática", 0x764, 0x664), Triple("Ayuda al estacionamiento", 0x75D, 0x65D),
        Triple("Presión de neumáticos", 0x6AF, 0x68F), Triple("Radar delantero", 0x6B6, 0x696), Triple("Freno de estacionamiento", 0x6B3, 0x693), Triple("Faros", 0x6B7, 0x697), Triple("Aditivo del filtro de partículas", 0x6C1, 0x601)).map { Module(it.first, it.second, it.third) }
    private val toyota = of(8, "Frenos ABS / estabilidad" at 0x7B0, "Dirección asistida" at 0x7A1, "Airbag" maybe 0x780) + GEARBOX
    private val hyundai = of(8, "Frenos ABS / estabilidad" at 0x7D1, "Dirección asistida" at 0x7D4, "Radar delantero" at 0x7D0, "Cámara delantera" at 0x7C4, "Airbag" maybe 0x7D2, "Carrocería (BCM)" maybe 0x7A0, "Tablero" maybe 0x7C6) + GEARBOX
    private val ford = of(8, "Frenos ABS / estabilidad" at 0x760, "Dirección asistida" at 0x730, "Radar delantero" at 0x764, "Cámara delantera" at 0x706, "Airbag" maybe 0x737, "Carrocería (BCM)" maybe 0x726, "Tablero" maybe 0x720) + GEARBOX
    private val vw = of(0x6A, "Airbag" at 0x715, "Dirección asistida" at 0x712, "Radar delantero" at 0x757, "Frenos ABS / estabilidad" maybe 0x713, "Tablero" maybe 0x714, "Carrocería (BCM)" maybe 0x70E, "Puerta de enlace" maybe 0x710) + GEARBOX
    private val subaru = of(8, "Frenos ABS / estabilidad" at 0x7B0, "Dirección asistida" at 0x746, "Cámara delantera" at 0x787) + GEARBOX
    private val chrysler = of(-0x280, "Airbag" at 0x744, "Frenos ABS / estabilidad" at 0x747, "Tablero" at 0x742, "Dirección asistida" at 0x75A, "Radar delantero" at 0x753) + GEARBOX
    /** Marca sin mapa: direcciones habituales. Se informa lo que responde, sin inventarle un nombre. */
    private val generic = listOf(GEARBOX) + (listOf(0x7E2, 0x7E3, 0x7E4, 0x7E5, 0x7E6, 0x7E7, 0x7B0, 0x7A1, 0x7A0, 0x7D1, 0x7D2, 0x7D4, 0x7C6, 0x760, 0x730, 0x737, 0x726, 0x720).map { it to 8 } + listOf(0x740, 0x742, 0x743, 0x745).map { it to 0x20 }).map { (a, o) -> Module("Módulo %03X".format(a), a, a + o) }

    private val BRANDS = listOf("nissan infiniti" to nissan, "renault dacia" to renault, "peugeot citroen ds opel" to psa, "toyota lexus daihatsu" to toyota, "hyundai kia genesis" to hyundai, "ford mazda" to ford,
        "volkswagen audi seat skoda cupra" to vw, "subaru" to subaru, "chrysler dodge jeep ram" to chrysler)
    fun forMake(make: String): Pair<List<Module>, Boolean> { val w = Catalog.fold(make).split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        return BRANDS.firstOrNull { b -> b.first.split(' ').any { it in w } }?.let { it.second to true } ?: (generic to false) }
    fun isNissan(make: String) = forMake(make).first === nissan
    fun isPsa(make: String) = forMake(make).first === psa
    fun usesKwp(make: String) = forMake(make).first.let { it === nissan || it === renault || it === psa }
}

/** Tipos de falla de la norma SAE J2012 / ISO 15031-6 (el sufijo del código). */
object Failures {
    private val T = mapOf(0x01 to "Falla eléctrica general", 0x02 to "Falla de señal general", 0x04 to "Falla interna del módulo", 0x07 to "Falla mecánica", 0x08 to "Falla de comunicación", 0x09 to "Falla de componente",
        0x11 to "Cortocircuito a masa", 0x12 to "Cortocircuito a positivo", 0x13 to "Circuito abierto", 0x14 to "Cortocircuito a masa o circuito abierto", 0x15 to "Cortocircuito a positivo o circuito abierto", 0x16 to "Voltaje bajo el mínimo", 0x17 to "Voltaje sobre el máximo", 0x18 to "Corriente bajo el mínimo", 0x19 to "Corriente sobre el máximo",
        0x1A to "Resistencia bajo el mínimo", 0x1B to "Resistencia sobre el máximo", 0x1C to "Voltaje fuera de rango", 0x1F to "Falla intermitente", 0x21 to "Señal muy débil", 0x22 to "Señal muy fuerte", 0x29 to "Señal no válida", 0x2F to "Señal errática", 0x31 to "Sin señal", 0x38 to "Frecuencia incorrecta",
        0x41 to "Error de suma de verificación", 0x42 to "Error de memoria", 0x44 to "Error de memoria de datos", 0x46 to "Error en la memoria de calibración", 0x47 to "Error del supervisor interno", 0x49 to "Falla electrónica interna", 0x4A to "Componente incorrecto", 0x4B to "Temperatura excesiva", 0x51 to "Sin programar", 0x54 to "Falta calibración", 0x55 to "Sin configurar", 0x56 to "Configuración no válida",
        0x61 to "Error de cálculo de la señal", 0x62 to "Señales que no coinciden", 0x64 to "Señal poco creíble", 0x71 to "Actuador trabado", 0x72 to "Actuador trabado abierto", 0x73 to "Actuador trabado cerrado", 0x77 to "No alcanza la posición pedida", 0x81 to "Dato recibido no válido", 0x82 to "Contador de mensajes incorrecto", 0x83 to "Mensaje dañado", 0x86 to "Señal recibida no válida", 0x87 to "Falta un mensaje de otro módulo", 0x88 to "Bus de comunicación apagado",
        0x92 to "Rendimiento incorrecto", 0x93 to "No funciona", 0x96 to "Falla interna del componente", 0x97 to "Obstruido", 0x98 to "Temperatura excesiva del sistema")
    fun text(b: Int) = T[b]
    /** Por qué un módulo rechazó la consulta. */
    fun refusal(nrc: Int) = when (nrc) { 0x11, 0x12, 0x31 -> "No admite esta forma de lectura"; 0x22 -> "Condiciones no cumplidas"; 0x33, 0x34, 0x35 -> "Pide autorización de la marca"; 0x7E, 0x7F, 0x80 -> "Pide una sesión especial"; 0x78 -> "Demoró demasiado"; else -> "Rechazó la lectura (%02X)".format(nrc) }
}

/** Traduce las respuestas de fallas. null = la respuesta no tiene la forma esperada. */
object ModuleCodes {
    private fun code(a: Int, b: Int) = Dtc.code(a, b)
    /** UDS 19 02: 59 02 máscara [DTC de 3 bytes, estado]... */
    fun uds(b: IntArray): List<ModuleCode>? {
        if (b.size < 3 || b[0] != 0x59 || b[1] != 2 || (b.size - 3) % 4 != 0) return null
        return b.drop(3).chunked(4).filter { (it[0] or it[1] or it[2]) != 0 && it[3] and 0x0D != 0 }.map { ModuleCode(code(it[0], it[1]), it[2], when { it[3] and 1 != 0 -> CodeState.ACTIVE; it[3] and 8 != 0 -> CodeState.STORED; else -> CodeState.PENDING }) }.distinctBy { it.full }
    }
    /** KWP2000 18 y 17: 58/57 cantidad [DTC de 2 bytes, estado]... */
    fun kwp(b: IntArray): List<ModuleCode>? {
        if (b.size < 2 || b[0] != 0x58 && b[0] != 0x57 || b.size != 2 + b[1] * 3) return null
        return b.drop(2).chunked(3).filter { (it[0] or it[1]) != 0 }.map { ModuleCode(code(it[0], it[1]), null, when (it[2] and 0x60) { 0x60 -> CodeState.ACTIVE; 0x40 -> CodeState.PENDING; 0x20 -> CodeState.STORED; else -> CodeState.UNKNOWN }) }.distinctBy { it.full }
    }
}
