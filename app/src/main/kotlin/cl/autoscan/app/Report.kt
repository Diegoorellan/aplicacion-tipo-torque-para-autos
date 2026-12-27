package cl.autoscan.app

import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import cl.autoscan.core.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun date(t: Long): String = SimpleDateFormat("d MMM yyyy, HH:mm", Locale("es", "CL")).format(Date(t))

object Share {
    fun file(c: Context, f: File, mime: String) {
        val uri = FileProvider.getUriForFile(c, "cl.autoscan.app.files", f)
        c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Compartir").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Informe A4. El dibujo está separado del PDF para poder revisarlo como imagen. */
class Report(private val car: Car?, private val d: Diag?, private val face: Typeface, private val pair: Pair<ScanRecord, ScanRecord>? = null) {
    private var y = 0f; private lateinit var cv: Canvas; private lateinit var next: () -> Canvas
    private fun paint(size: Float, color: Int = INK, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color; typeface = face; fontVariationSettings = "'wght' ${if (bold) 650 else 420}, 'wdth' 95" }

    private fun text(s: String, size: Float, color: Int = INK, bold: Boolean = false, x: Float = M, gap: Float = 4f) {
        val l = StaticLayout.Builder.obtain(s, 0, s.length, paint(size, color, bold), (W - M - x).toInt()).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
        room(l.height + gap)
        cv.save(); cv.translate(x, y); l.draw(cv); cv.restore(); y += l.height + gap
    }
    private fun room(h: Float) { if (y + h > H - 50) { cv = next(); y = M } }
    private fun head(s: String) { room(95f); y += 12; text(s, 13f, INK, true, gap = 3f); cv.drawLine(M, y, W - M, y, Paint().apply { color = 0xFFB9C1CA.toInt(); strokeWidth = .7f }); y += 7 }
    private fun row(k: String, v: String) {
        val l = StaticLayout.Builder.obtain(v, 0, v.length, paint(10f), (W - M - 210).toInt()).build()
        room(l.height + 3f)
        cv.drawText(k, M, y + l.getLineBaseline(0), paint(10f, GRAY)); cv.save(); cv.translate(210f, y); l.draw(cv); cv.restore(); y += l.height + 3
    }

    fun draw(newPage: () -> Canvas) {
        next = newPage; cv = newPage(); y = M
        text(if (d == null) "Comparación de escaneos" else "Informe de diagnóstico", 22f, INK, true)
        text((car?.title ?: "Auto sin identificar") + ", " + date(d?.at ?: pair!!.second.date), 11f, GRAY)
        if (d?.demo ?: pair!!.second.demo) text("DATOS DE DEMOSTRACIÓN: no corresponden a un auto real", 11f, RED, true)
        head("Vehículo")
        car?.let { c -> listOf("VIN" to c.vin, "Patente" to c.plate, "Motor" to c.engine, "Kilometraje" to if (c.km > 0) "${fmt(c.km.toDouble(), 0)} km" else "").filter { it.second.isNotBlank() }.forEach { row(it.first, it.second) } }
        pair?.let(::compared); d?.let(::diagnosis)
        y += 14; text("Generado con AutoScan Pro. Las causas son orientativas y no reemplazan la revisión de un mecánico.", 8.5f, GRAY)
    }

    private fun compared(p: Pair<ScanRecord, ScanRecord>) {
        val c = Comparison(p.first.systems, p.second.systems)
        head("Escaneos comparados"); row("Antes", date(p.first.date)); row("Después", date(p.second.date))
        listOf("Ya no aparecen" to c.gone, "Siguen" to c.same, "Nuevas" to c.new).forEach { (n, l) -> head("$n (${l.size})"); if (l.isEmpty()) text("Ninguna", 10f, GRAY); l.forEach { (s, x) -> row(x, DtcCatalog.info(x.substringBefore('-')).title + " ($s)") } }
        if (c.notCompared.isNotEmpty()) { head("Sin comparar"); text("Se leyeron en uno solo de los escaneos: ${c.notCompared.joinToString(", ")}.", 10f, GRAY) }
        y += 6; text("Tras borrar los códigos, una falla puede tardar varios viajes en volver a aparecer.", 9.5f, GRAY)
    }

    private fun diagnosis(d: Diag) {
        d.modules?.let { m -> head("Sistemas revisados"); row(ScanRecord.ENGINE, if (d.report.confirmed == null) "No respondió" else if (d.report.all.isEmpty()) (if (d.report.incomplete) "Lectura incompleta" else "Sin fallas") else "${d.report.all.size} con falla".replace("1 con falla", "1 falla").replace(" con falla", " fallas"))
            m.modules.forEach { x -> row(x.module.label, when (x.state) { ModuleState.CLEAN -> "Sin fallas"; ModuleState.CODES -> if (x.codes.size == 1) "1 falla" else "${x.codes.size} fallas"; else -> x.note }) }
            cl.autoscan.app.ui.unread(m).forEach { row(it, "No revisado") }
            if (m.note.isNotEmpty()) text(m.note, 9.5f, GRAY); if (m.tried > 0) text("Respondieron ${m.modules.size} de ${m.tried} módulos consultados. Los que no aparecen no se pudieron revisar.", 9.5f, GRAY) }
        head("Fallas del motor y emisiones")
        if (d.report.incomplete) text("Lectura incompleta: podrían faltar códigos.", 10f, RED, true)
        listOf("Confirmados" to d.report.confirmed, "Pendientes" to d.report.pending, "Permanentes" to d.report.permanent).forEach { (n, l) ->
            when { l == null -> row(n, "El auto no respondió esta consulta"); l.isEmpty() -> row(n, "Ninguno")
                n == "Permanentes" && l.all { it in d.report.confirmed.orEmpty() || it in d.report.pending.orEmpty() } -> row(n, l.joinToString(", ") + " (detallados arriba)")
                else -> { text(n, 11f, INK, true); l.forEach { c -> val i = DtcCatalog.info(c)
                    text("$c  ${i.title}", 11f, INK, true, M + 8, 1f); text("Gravedad: ${i.severity.label}. ${i.severity.advice}", 9.5f, GRAY, x = M + 8, gap = 1f)
                    if (i.causes.isNotEmpty()) text("Causas probables: ${i.causes.joinToString("; ")}.", 9.5f, GRAY, x = M + 8, gap = 1f); text("Primera revisión: ${i.firstCheck}", 9.5f, GRAY, x = M + 8, gap = 8f) } } }
        }
        d.modules?.modules?.filter { it.codes.isNotEmpty() }?.forEach { m -> head("Fallas de ${m.module.label}"); m.codes.forEach { c -> val i = DtcCatalog.info(c.code); text("${c.full}  ${i.title}", 11f, INK, true, M + 8, 1f); text(listOfNotNull(c.state.label, c.failureText, "Primera revisión: ${i.firstCheck}").joinToString(". "), 9.5f, GRAY, x = M + 8, gap = 8f) } }
        d.frame?.let { f -> head("Datos al momento de la falla ${f.code.orEmpty()}"); f.values.forEach { (p, v) -> row(p.name, "${fmt(v, p.decimals)} ${p.unit}") } }
        d.ready?.let { r -> head("Pruebas de emisiones"); row("Luz de falla", if (r.mil) "Encendida" else "Apagada"); r.monitors.forEach { row(it.name, if (it.complete) "Completa" else "Incompleta") } }
        d.tests?.filter { it.run && !it.passed }?.takeIf { it.isNotEmpty() }?.let { l -> head("Autopruebas fuera de límite"); l.forEach { row(it.monitor, "${it.test}: ${fmt(it.value, it.decimals)} ${it.unit} (límites ${fmt(it.min, it.decimals)} a ${fmt(it.max, it.decimals)})") } }
    }

    fun save(c: Context): File {
        val doc = PdfDocument(); var page: PdfDocument.Page? = null; var n = 0
        draw { page?.let(doc::finishPage); page = doc.startPage(PdfDocument.PageInfo.Builder(W.toInt(), H.toInt(), ++n).create()); page!!.canvas }
        page?.let(doc::finishPage)
        val f = File(File(c.cacheDir, "share").apply { mkdirs() }, "${if (d == null) "Comparacion" else "Informe"} ${SimpleDateFormat("yyyy-MM-dd HH-mm", Locale.US).format(Date(d?.at ?: pair!!.second.date))}${if (d?.demo ?: pair!!.second.demo) " DEMO" else ""}.pdf")
        f.outputStream().use(doc::writeTo); doc.close(); return f
    }
    companion object { const val W = 595f; const val H = 842f; const val M = 44f; private const val INK = 0xFF14181D.toInt(); private const val GRAY = 0xFF55606B.toInt(); private const val RED = 0xFFB3261E.toInt() }
}
