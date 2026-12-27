package cl.autoscan.core

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Maintenance(val id: String, val name: String, val everyKm: Int, val everyMonths: Int, val lastKm: Int, val lastDate: Long) {
    /** Fracción de vida usada; 1 o más = vencida. */
    fun used(km: Int, now: Long): Double {
        val a = if (everyKm > 0 && km > 0) (km - lastKm).toDouble() / everyKm else 0.0
        val b = if (everyMonths > 0) (now - lastDate) / (everyMonths * 30.44 * 86_400_000) else 0.0
        return maxOf(a, b, 0.0)
    }
}
data class ScanRecord(val date: Long, val codes: List<String>, val action: String, val frame: String, val demo: Boolean, val modules: Map<String, List<String>> = emptyMap()) {
    val systems get() = modules.ifEmpty { mapOf(ENGINE to codes) }
    companion object { const val ENGINE = "Motor y emisiones" }
}
data class Car(
    val id: String, val name: String = "", val vin: String = "", val plate: String = "", val make: String = "", val model: String = "", val year: String = "", val engine: String = "",
    val displacementL: Double = 0.0, val diesel: Boolean = false, val massKg: Int = 1400, val km: Int = 0, val color: String = "", val tires: String = "", val oil: String = "",
    val notes: String = "", val photo: String = "", val specs: Map<String, String> = emptyMap(), val ecu: Map<String, String> = emptyMap(),
    val scans: List<ScanRecord> = emptyList(), val maintenance: List<Maintenance> = emptyList(),
) {
    val title get() = name.ifBlank { listOf(make, model, year).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Mi auto" } }
    fun withSpecs(m: Map<String, String>): Car = copy(specs = specs.filterKeys { it == Catalog.KEY } + m,
        make = make.ifBlank { m["Make"].orEmpty().lowercase().replaceFirstChar { it.uppercase() }.let { if (it.length <= 3) it.uppercase() else it } }, model = model.ifBlank { m["Model"].orEmpty() }, year = year.ifBlank { m["ModelYear"].orEmpty() },
        engine = engine.ifBlank { listOfNotNull(m["DisplacementL"]?.let { Vpic.value("DisplacementL", it) + " L" }, m["EngineCylinders"]?.let { "$it cil." }).joinToString(", ") },
        displacementL = if (displacementL > 0) displacementL else m["DisplacementL"]?.toDoubleOrNull() ?: 0.0,
        diesel = diesel || m["FuelTypePrimary"] == "Diesel", massKg = m["CurbWeightLB"]?.toDoubleOrNull()?.let { if (massKg == 1400) (it * .45359).toInt() + 75 else massKg } ?: massKg)
}
data class Garage(val cars: List<Car> = emptyList(), val currentId: String = "") {
    val current get() = cars.firstOrNull { it.id == currentId } ?: cars.firstOrNull()
    fun update(c: Car) = copy(cars = if (cars.any { it.id == c.id }) cars.map { if (it.id == c.id) c else it } else cars + c, currentId = currentId.ifEmpty { c.id })
}

/** Guarda en JSON con respaldo. Un archivo dañado nunca se sobrescribe: queda renombrado. */
class GarageStore(private val dir: File) {
    private val file = File(dir, "garaje.json")
    private val bak = File(dir, "garaje.bak")

    fun load(): Garage {
        for (f in listOf(file, bak)) if (f.exists()) try { return fromJson(JSONObject(f.readText())) } catch (e: Exception) {
            f.renameTo(File(dir, "${f.name}.danado-${System.currentTimeMillis()}")) }
        return Garage()
    }

    @Synchronized fun save(g: Garage) {
        dir.mkdirs()
        val tmp = File(dir, "garaje.tmp")
        tmp.writeText(toJson(g).toString())
        if (file.exists()) file.copyTo(bak, overwrite = true)
        if (!tmp.renameTo(file)) { tmp.copyTo(file, overwrite = true); tmp.delete() }
    }

    private fun toJson(g: Garage) = JSONObject().put("v", 1).put("actual", g.currentId).put("autos", JSONArray(g.cars.map { c ->
        JSONObject().put("id", c.id).put("name", c.name).put("vin", c.vin).put("plate", c.plate).put("make", c.make).put("model", c.model).put("year", c.year).put("engine", c.engine)
            .put("disp", c.displacementL).put("diesel", c.diesel).put("mass", c.massKg).put("km", c.km).put("color", c.color).put("tires", c.tires).put("oil", c.oil).put("notes", c.notes).put("photo", c.photo)
            .put("specs", JSONObject(c.specs)).put("ecu", JSONObject(c.ecu))
            .put("scans", JSONArray(c.scans.map { JSONObject().put("d", it.date).put("c", JSONArray(it.codes)).put("a", it.action).put("f", it.frame).put("demo", it.demo).put("m", JSONObject(it.modules.mapValues { x -> JSONArray(x.value) })) }))
            .put("maint", JSONArray(c.maintenance.map { JSONObject().put("id", it.id).put("n", it.name).put("km", it.everyKm).put("mo", it.everyMonths).put("lk", it.lastKm).put("ld", it.lastDate) }))
    }))

    private fun <T> JSONArray.objs(f: (JSONObject) -> T) = (0 until length()).map { f(getJSONObject(it)) }
    private fun JSONObject.strs() = keys().asSequence().associateWith { getString(it) }
    private fun fromJson(o: JSONObject) = Garage(o.getJSONArray("autos").objs { c ->
        Car(c.getString("id"), c.optString("name"), c.optString("vin"), c.optString("plate"), c.optString("make"), c.optString("model"), c.optString("year"), c.optString("engine"),
            c.optDouble("disp", 0.0), c.optBoolean("diesel"), c.optInt("mass", 1400), c.optInt("km"), c.optString("color"), c.optString("tires"), c.optString("oil"), c.optString("notes"), c.optString("photo"),
            c.getJSONObject("specs").strs(), c.getJSONObject("ecu").strs(),
            c.getJSONArray("scans").objs { s -> ScanRecord(s.getLong("d"), s.getJSONArray("c").let { a -> (0 until a.length()).map { a.getString(it) } }, s.optString("a"), s.optString("f"), s.optBoolean("demo"),
                s.optJSONObject("m")?.let { m -> m.keys().asSequence().associateWith { k -> m.getJSONArray(k).let { a -> (0 until a.length()).map { a.getString(it) } } } }.orEmpty()) },
            c.getJSONArray("maint").objs { m -> Maintenance(m.getString("id"), m.getString("n"), m.getInt("km"), m.getInt("mo"), m.getInt("lk"), m.getLong("ld")) })
    }, o.optString("actual"))
}
