package cl.autoscan.app

import android.content.Context
import android.os.PowerManager
import cl.autoscan.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

sealed interface Link {
    data object Off : Link
    data class Connecting(val step: String) : Link
    data class On(val demo: Boolean, val limited: Boolean) : Link
    data class Retrying(val n: Int) : Link
    data class Failed(val why: String) : Link
}
data class Diag(val at: Long, val report: DtcReport, val ready: Readiness?, val frame: FreezeFrame?, val demo: Boolean, val modules: FullScan? = null, val tests: List<SelfTest>? = null)
data class Step(val i: Int, val n: Int, val name: String)
data class Alert(val id: Long, val text: String)

/** Estado único de la app. Vive en Application para que la conexión siga con la pantalla apagada. */
class Engine(private val ctx: Context, private val open: (Context, Target, (Closeable) -> Unit) -> ObdTransport = Links::open) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val io = Dispatchers.IO
    private val store = GarageStore(ctx.filesDir)
    private val prefs = SettingsStore(ctx)
    val tripsDir = File(ctx.filesDir, "trips")

    val settings = MutableStateFlow(prefs.load())
    val link = MutableStateFlow<Link>(Link.Off)
    val values = MutableStateFlow<Map<Int, Double>>(emptyMap())
    val supported = MutableStateFlow<Set<Int>>(emptySet())
    val garage = MutableStateFlow(store.load())
    private val demoCar = MutableStateFlow(Car("demo", name = "Auto de demostración", vin = "", km = 128430))
    val diag = MutableStateFlow<Diag?>(null)
    val alert = MutableStateFlow<Alert?>(null)
    val step = MutableStateFlow<Step?>(null)
    val tests = MutableStateFlow<List<SelfTest>?>(null)
    val adapter = MutableStateFlow<AdapterCheck?>(null)
    val rate = MutableStateFlow(0)
    /** El auto conectado no entregó su VIN por ningún camino. */
    val vinMissing = MutableStateFlow(false)
    /** VIN que solo se puede identificar por internet y aún falta el permiso. */
    val askOnline = MutableStateFlow(false)
    val log = TechLog()
    @Volatile private var halt = false
    val trip = MutableStateFlow<TripRecorder?>(null)
    val trips = MutableStateFlow(TripRecorder.list(tripsDir))
    val accel = MutableStateFlow<Pair<AccelTimer.State, Double>?>(null)
    val car: StateFlow<Car?> = combine(link, garage, demoCar) { l, g, d -> if (l is Link.On && l.demo) d else g.current }
        .stateIn(scope, SharingStarted.Eagerly, garage.value.current)
    val simulator get() = transport as? SimulatedCar

    @Volatile var watched: Set<Int> = emptySet()
    @Volatile private var timer: AccelTimer? = null
    private val mutex = Mutex()
    private var job: Job? = null
    @Volatile private var session: ObdSession? = null
    @Volatile private var transport: ObdTransport? = null
    @Volatile private var opening: Closeable? = null
    private val history = HashMap<Int, ArrayDeque<Pair<Float, Float>>>()
    private val born = System.nanoTime()
    private var monitor = AlertMonitor()
    private var lock: PowerManager.WakeLock? = null
    private val isDemo get() = (link.value as? Link.On)?.demo == true

    fun set(f: (Settings) -> Settings) { settings.update(f); prefs.save(settings.value) }

    // --- Conexión ---
    fun connect(t: Target) {
        set { it.copy(target = t) }
        val old = job
        closeNow()
        link.value = Link.Connecting("Conectando con ${t.label}")
        job = scope.launch(io) { old?.cancelAndJoin(); run(t) }
    }
    fun disconnect() {
        val old = job; job = null
        old?.cancel(); closeNow(); stopTrip()
        link.value = Link.Off
        scope.launch { old?.join(); if (job == null) { clear(); link.value = Link.Off } }
    }
    private fun closeNow() { runCatching { opening?.close() }; runCatching { transport?.close() } }
    private fun clear() { session = null; transport = null; opening = null; values.value = emptyMap(); synchronized(history) { history.clear() } }

    private suspend fun run(t: Target) {
        var ever = false; var tries = 0; var askVin = true
        while (currentCoroutineContext().isActive) {
            var why = "Se perdió la conexión con el adaptador."
            try {
                val tr = open(ctx, t) { opening = it; }
                transport = tr
                val s = ObdSession(tr, log)
                s.connect { m -> if (!ever) link.value = Link.Connecting(m) }
                currentCoroutineContext().ensureActive()
                session = s; supported.value = s.supported; monitor = AlertMonitor(); if (!ever) { diag.value = null; tests.value = null; adapter.value = null }
                link.value = Link.On(tr.isDemo, s.limitedAdapter); if (!ever) LinkService.start(ctx); ever = true; tries = 0
                // Si buscar el VIN falla, no se repite al reconectar: podría ser justo lo que cuelga el adaptador.
                if (askVin) {
                    vinMissing.value = false
                    val id = mutex.withLock { runCatching { if (s.isDemo) s.vin() else s.findVin() }.getOrNull() }
                    if (id != null) { assignVin(id); identify() } else { askVin = false; vinMissing.value = !tr.isDemo }
                }
                // En diésel el consumo calculado por aire sería falso: se marca apenas el auto lo declara.
                if (mutex.withLock { runCatching { s.isDiesel() }.getOrNull() } == true && car.value?.diesel != true) editCar { it.copy(diesel = true) }
                poll(s)
            } catch (e: CancellationException) { throw e }
            catch (e: SecurityException) { why = "Falta el permiso de Bluetooth (Dispositivos cercanos)."; ever = false }
            catch (e: IOException) { currentCoroutineContext().ensureActive(); if (e is ObdException) why = e.message!! }
            finally { withContext(NonCancellable) { closeNow(); clear() } }
            if (!ever || ++tries > 5) { stopTrip(); link.value = Link.Failed(why); return }
            link.value = Link.Retrying(tries)
            delay(1500L * tries)
        }
    }

    private suspend fun poll(s: ObdSession) {
        var turn = 0; var timeouts = 0; var lastRow = 0L; var reads = 0; var since = System.nanoTime()
        val raw = HashMap<Int, Double>()
        while (true) {
            currentCoroutineContext().ensureActive()
            val racing = timer != null
            val fast = if (racing) listOf(0x0D) else listOf(0x0C, 0x0D).filter { it in s.supported }
            val base = watched + setOf(0x05, Pids.VOLT, 0x10, 0x0B, 0x0F, 0x5E, 0x62, 0x63) + trip.value?.cols.orEmpty()
            val slow = if (racing) emptyList() else base.filter { it == Pids.VOLT || it in s.supported && it !in fast }.sorted()
            val batch = fast + if (slow.isEmpty()) emptyList() else List(minOf(2, slow.size)) { slow[turn++ % slow.size] }
            if (batch.isEmpty()) delay(200)
            for (id in batch) {
                val v = try { mutex.withLock { runInterruptible { s.read(id) } }.also { timeouts = 0 } }
                catch (e: ObdTimeout) { if (++timeouts >= 4) throw ObdException("El adaptador dejó de responder."); null }
                if (v == null) raw.remove(id) else { raw[id] = v; reads++; if (id == 0x0D) tick(v) }
            }
            val all = raw + Estimates.derived(raw, car.value)
            val t = now()
            synchronized(history) { for ((k, v) in all) if (k in batch || k >= Pids.LPH) history.getOrPut(k) { ArrayDeque() }.apply { addLast(t to v.toFloat()); while (size > 1500 || first().first < t - 120) removeFirst() } }
            values.value = all
            if (settings.value.alerts) monitor.check(all, settings.value.limits).takeIf { it.isNotEmpty() }?.joinToString("\n")?.let { alert.value = Alert(System.nanoTime(), it); Notify.alert(ctx, it) }
            val now = System.nanoTime()
            if (now - since > 2_000_000_000L) { rate.value = (reads * 1e9 / (now - since)).toInt(); reads = 0; since = now }
            if (now - lastRow > 1_000_000_000L) { lastRow = now; trip.value?.let { r -> synchronized(r) { runCatching { r.row(all) } } } }
        }
    }
    /** Segundos desde que se abrió la app: eje de tiempo común de los gráficos. */
    fun now() = ((System.nanoTime() - born) / 1e9).toFloat()
    fun samples(id: Int): List<Pair<Float, Float>> = synchronized(history) { history[id]?.toList().orEmpty() }
    fun history(id: Int): List<Float> = samples(id).map { it.second }

    private suspend fun <T> withSession(f: (ObdSession) -> T): T = withContext(io) { mutex.withLock { f(session ?: throw ObdException("Conecta el adaptador primero.")) } }

    // --- Diagnóstico ---
    private fun scanNow(s: ObdSession): Diag = Diag(System.currentTimeMillis(), s.readDtcs(false), runCatching { s.readiness() }.getOrNull(), runCatching { s.freezeFrame() }.getOrNull(), s.isDemo)
    /** Los códigos permanentes van al final: si cuelgan el adaptador, lo demás ya está leído. Se recuerda para no repetirlo. */
    private fun permanent(s: ObdSession, d: Diag): Diag {
        s.permanentHangs = settings.value.skipPermanent && !s.isDemo
        val p = runCatching { s.permanentDtcs() }.getOrNull()
        if (s.permanentHangs && !settings.value.skipPermanent) set { it.copy(skipPermanent = true) }
        return d.copy(report = d.report.with(p))
    }
    private fun record(d: Diag, action: String) = editCar { it.copy(scans = (listOf(ScanRecord(d.at, d.report.all, if (d.report.incomplete) INCOMPLETE else action, frameText(d.frame), d.demo, systems(d))) + it.scans).take(200)) }
    fun frameText(f: FreezeFrame?) = f?.let { "${it.code}: " + it.values.joinToString(", ") { (p, v) -> "${p.short} ${fmt(v, p.decimals)} ${p.unit}" } }.orEmpty()

    /** Solo los módulos que se leyeron bien: los demás no se pueden comparar. */
    private fun systems(d: Diag) = mapOf(ScanRecord.ENGINE to d.report.all) + d.modules?.modules.orEmpty().filter { it.state == ModuleState.CLEAN || it.state == ModuleState.CODES }.associate { m -> m.module.label to m.codes.map { it.full } }

    fun stopScan() { halt = true }
    suspend fun fullScan(): Diag { halt = false
        return try { withSession { s ->
            var d = scanNow(s)
            // Con el motor apagado se puede preguntar el VIN a más módulos que al conectar.
            if (vinMissing.value && !isDemo) runCatching { s.findVin() }.getOrNull()?.let { vinMissing.value = false; assignVin(it); identify() }
            val make = if (isDemo) "Nissan" else car.value?.make.orEmpty()
            // Lo ya leído se muestra aunque el adaptador se caiga a mitad del escaneo.
            try { d = d.copy(modules = s.scanModules(make, { halt }) { i, n, name -> step.value = Step(i, n, name) }); step.value = null; if (!halt) d = permanent(s, d.copy(tests = s.selfTests())) }
            catch (e: IOException) { if (d.report.confirmed == null) throw e; if (d.modules == null) d = d.copy(modules = FullScan(emptyList(), 0, true, false, "El adaptador se desconectó durante el escaneo de módulos, así que solo se leyó el motor. Intenta otra vez.")) }
            d } } finally { step.value = null }
            .also { diag.value = it; it.tests?.let { t -> tests.value = t }; if (it.report.confirmed != null) record(it, if (it.modules!!.tried > 0) "Escaneo completo" else "Lectura del motor") }
    }
    suspend fun readTests() { tests.value = withSession { it.selfTests() } }
    suspend fun checkAdapter() { adapter.value = withSession { it.checkAdapter() } }

    suspend fun scan(): Diag = withSession { permanent(it, scanNow(it)) }.also { diag.value = it; if (it.report.confirmed != null) record(it, "Lectura del motor") }

    suspend fun clearCodes(): ClearResult = withSession { s ->
        val before = scanNow(s)
        if (before.report.confirmed == null) return@withSession ClearResult.Failed("No se pudieron leer los códigos para guardar la copia, así que no se borró nada.")
        record(before, "Copia antes de borrar")
        val r = s.clearDtcs()
        if (r is ClearResult.Ok) { Thread.sleep(600); val after = permanent(s, scanNow(s)); diag.value = after; tests.value = null; record(after, "Después de borrar") }
        r
    }
    suspend fun console(c: String) = withSession { it.console(c) }
    suspend fun readEcu(): EcuInfo = withSession { it.ecuInfo() }.also { e ->
        if (car.value?.vin.isNullOrBlank() && e.vin != null) assignVin(e.vin!!)
        editCar { c -> c.copy(vin = c.vin.ifBlank { e.vin.orEmpty() }, km = e.odometerKm?.toInt()?.takeIf { it > c.km } ?: c.km, ecu = buildMap {
            put("Protocolo", e.protocol); put("Adaptador", e.adapter); e.standard?.let { put("Norma OBD", it) }; e.fuel?.let { put("Combustible informado", it) }
            if (e.names.isNotEmpty()) put("Módulos", e.names.joinToString(", ")); if (e.calIds.isNotEmpty()) put("Calibración (CALID)", e.calIds.joinToString("\n")); if (e.cvns.isNotEmpty()) put("Verificación (CVN)", e.cvns.joinToString("\n"))
            put("Sensores disponibles", e.supported.toString()); e.odometerKm?.let { put("Odómetro informado", "${fmt(it, 0)} km") } }) }
    }

    companion object { const val INCOMPLETE = "Lectura incompleta" }

    // --- Garaje ---
    fun editCar(f: (Car) -> Car) {
        if (isDemo) { demoCar.update(f); return }
        garage.update { g -> g.update(f(g.current ?: Car(UUID.randomUUID().toString()))) }
        store.save(garage.value)
    }
    fun addCar() { garage.update { g -> Car(UUID.randomUUID().toString()).let { g.update(it).copy(currentId = it.id) } }; store.save(garage.value) }
    fun pickCar(id: String) { garage.update { it.copy(currentId = id) }; store.save(garage.value) }
    fun deleteCar(id: String) { garage.update { g -> g.copy(cars = g.cars.filter { it.id != id }).let { it.copy(currentId = it.cars.firstOrNull()?.id.orEmpty()) } }; store.save(garage.value) }
    private fun named(c: Car, vin: String) = c.copy(vin = vin, make = c.make.ifBlank { Vin.decode(vin)?.maker.orEmpty() })
    private fun assignVin(vin: String) {
        if (isDemo) { demoCar.update { it.copy(vin = vin) }; return }
        garage.update { g ->
            val known = g.cars.firstOrNull { it.vin == vin }; val cur = g.current
            when { known != null -> g.copy(currentId = known.id)
                cur != null && cur.vin.isBlank() && (cur.make.isBlank() || Vin.decode(vin)?.maker.let { it == null || Catalog.fold(it) == Catalog.fold(cur.make) }) -> g.update(named(cur, vin))
                else -> named(Car(UUID.randomUUID().toString()), vin).let { g.update(it).copy(currentId = it.id) } }
        }
        store.save(garage.value)
    }
    /** Reconoce marca, modelo, año y motor desde el VIN. Primero sin internet; si no alcanza, en la base oficial, con permiso dado una sola vez. */
    fun identify() {
        if (isDemo) return
        val c = car0() ?: return
        if (!Vin.isValid(c.vin)) return
        editCar { it.identified() }
        val n = car0() ?: return
        if (n.model.isNotBlank() || (n.specs - Catalog.KEY).isNotEmpty()) return
        when (settings.value.vinOnline) { true -> scope.launch { runCatching { fetchSpecs(n.vin) } }; null -> askOnline.value = true; false -> {} }
    }
    private fun car0() = garage.value.current
    fun allowOnline(ok: Boolean) { askOnline.value = false; set { it.copy(vinOnline = ok) }; if (ok) identify() }
    fun chooseGearbox(box: String) = editCar { it.identified(box) }

    fun useCatalog(v: CatalogCar) = editCar { it.withCatalog(v) }
    suspend fun fetchSpecs(vin: String) {
        val m = withContext(io) {
            val c = URL(Vpic.url(vin)).openConnection() as HttpURLConnection
            c.connectTimeout = 10000; c.readTimeout = 20000
            try { if (c.responseCode != 200) throw IOException("La base de datos respondió ${c.responseCode}. Intenta más tarde."); Vpic.parse(c.inputStream.bufferedReader().readText()) }
            catch (e: org.json.JSONException) { throw IOException("La base de datos entregó una respuesta que no se pudo leer.") } finally { c.disconnect() }
        }
        editCar { c -> c.copy(vin = vin).withSpecs(m).identified() }
    }

    // --- Viajes y rendimiento ---
    fun startTrip() {
        if (link.value !is Link.On || trip.value != null) return
        trip.value = TripRecorder(tripsDir, car.value?.title ?: "Mi auto", isDemo, (TripRecorder.COLS + settings.value.tiles + settings.value.graph).distinct().filter { Pids[it] != null && (it >= Pids.VOLT || it in supported.value) })
        lock = ctx.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "autoscan:viaje").apply { acquire(12 * 3600_000L) }
    }
    fun stopTrip() {
        trip.value?.let { synchronized(it) { it.close() } }; trip.value = null
        lock?.let { if (it.isHeld) it.release() }; lock = null
        trips.value = TripRecorder.list(tripsDir)
    }
    fun deleteTrip(t: Trip) { t.file.delete(); File(t.file.path + ".json").delete(); trips.value = TripRecorder.list(tripsDir) }

    fun startTimer(target: Double) { timer = AccelTimer(target).also { accel.value = it.state to 0.0 } }
    fun stopTimer() { timer = null; accel.value = null }
    private fun tick(v: Double) { timer?.let { it.update(System.nanoTime() / 1e9, v); accel.value = it.state to it.elapsed; if (it.state == AccelTimer.State.DONE) timer = null } }
}

fun fmt(v: Double, dec: Int): String = "%,.${dec}f".format(java.util.Locale("es", "CL"), v)
