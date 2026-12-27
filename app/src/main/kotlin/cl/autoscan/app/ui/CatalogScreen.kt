package cl.autoscan.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cl.autoscan.app.*
import cl.autoscan.core.*
import kotlinx.coroutines.*

@Composable fun CatalogScreen(e: Engine, back: () -> Unit, say: (String) -> Unit) {
    val car = remember { e.car.value }; val k = LocalLook.current
    var q by rememberSaveable { mutableStateOf(car?.let { "${it.make} ${it.model}".trim() }.orEmpty().let { if (it.isEmpty()) it else "$it " }) }
    var year by rememberSaveable { mutableStateOf(car?.year.orEmpty()) }
    var found by remember { mutableStateOf<List<CatalogCar>?>(null) }; var makes by remember { mutableStateOf(emptyList<String>()) }; var pick by remember { mutableStateOf<CatalogCar?>(null) }
    LaunchedEffect(q, year) { delay(150); withContext(Dispatchers.Default) { val r = Catalog.search(q, year.toIntOrNull()); val m = Catalog.makes; withContext(Dispatchers.Main) { found = r; makes = m } } }
    Page("Catálogo", back) {
        Field("Marca, modelo y motor", q) { q = it }
        Field("Año del auto (opcional)", year, number = true) { year = it.filter(Char::isDigit).take(4) }
        val r = found
        when {
            r == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            q.isBlank() -> { Heading("Marcas"); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { makes.forEach { m -> FilterChip(false, { q = "$m " }, { Text(m) }, shape = RoundedCornerShape(10.dp)) } } }
            r.isEmpty() -> { Text("No hay autos con esas palabras", style = MaterialTheme.typography.titleMedium); Soft("Prueba solo con la marca y el modelo. Los autos importados usados o anteriores a 1997 pueden no estar: sus datos se escriben a mano.") }
            else -> {
                Soft(if (r.size > 60) "Se muestran 60 de ${r.size}. Agrega el motor o la caja, por ejemplo «1.6 manual»." else if (r.size == 1) "1 versión" else "${r.size} versiones")
                r.take(60).forEach { v -> Panel(Modifier.clickable(onClickLabel = "Ver ficha") { pick = v }) { Text("${v.make} ${v.name}", style = MaterialTheme.typography.titleMedium); Soft(v.summary); v.year?.let { Soft("Homologado en $it") } } }
            }
        }
    }
    pick?.let { v -> AlertDialog({ pick = null }, title = { Text("${v.make} ${v.model}") }, text = { Column(Modifier.verticalScroll(rememberScrollState())) {
        if (v.electric) Text("Los eléctricos suelen entregar pocos datos por OBD2.", color = k.warn)
        v.groups().forEach { g -> Heading(g.title); g.rows.forEach { Kv(it.label, it.value) } } } },
        confirmButton = { TextButton({ e.useCatalog(v); pick = null; say("Ficha guardada en tu auto."); back() }) { Text("Usar esta ficha") } }, dismissButton = { TextButton({ pick = null }) { Text("Volver", color = k.ink) } }) }
}
