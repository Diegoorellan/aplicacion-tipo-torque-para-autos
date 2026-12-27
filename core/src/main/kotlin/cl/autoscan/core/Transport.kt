package cl.autoscan.core

import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

class ObdTimeout(cmd: String, val partial: String = "") : IOException("El adaptador no respondió a $cmd")
class AdapterStuck : IOException("El adaptador dejó de responder. Si no vuelve solo, desenchúfalo 10 segundos y conéctalo otra vez.")

interface ObdTransport : Closeable {
    val isDemo: Boolean get() = false
    /** Recibe avisos internos, como una recuperación, para el registro técnico. */
    fun onNote(f: (String) -> Unit) {}
    /** Envía un comando y devuelve todo lo recibido hasta el indicador '>'. */
    @Throws(IOException::class) fun send(cmd: String, timeoutMs: Long): String
}

/** Últimos comandos y respuestas, para revisar un problema. Nunca guarda el VIN. */
class TechLog(private val max: Int = 3000) {
    private val lines = ArrayDeque<String>(); private val t0 = System.nanoTime()
    @Synchronized fun add(cmd: String, reply: String) {
        // Se deja ver un "sin datos" o un rechazo, que es lo útil, y se oculta todo lo que pueda traer parte del VIN.
        val hex = reply.count { it in '0'..'9' || it in 'A'..'F' }
        val r = if (PRIVATE.any(cmd::startsWith) && hex > 14) "[VIN oculto, ${hex / 2} bytes]" else reply.replace('\r', ' ').replace('\n', ' ').trim().replace(Regex(" +"), " ")
        lines += "%8d ms  %s -> %s".format((System.nanoTime() - t0) / 1_000_000, cmd, r); while (lines.size > max) lines.removeFirst()
    }
    private companion object { val PRIVATE = listOf("0902", "22F190", "1A90", "2181") }
    @Synchronized fun text() = lines.joinToString("\n")
}
class LogTransport(private val t: ObdTransport, private val log: TechLog) : ObdTransport by t {
    init { t.onNote { log.add("--", it) } }
    override fun send(cmd: String, timeoutMs: Long): String = try { t.send(cmd, timeoutMs).also { log.add(cmd, it) } } catch (e: IOException) { log.add(cmd, "ERROR ${e.message}" + if (e is ObdTimeout && e.partial.isNotBlank()) " | alcanzó a llegar: ${e.partial}" else ""); throw e }
}

class StreamTransport(private val input: InputStream, private val output: OutputStream, private val onClose: () -> Unit) : ObdTransport {
    private var pending = false
    private var note: (String) -> Unit = {}
    override fun onNote(f: (String) -> Unit) { note = f }

    override fun send(cmd: String, timeoutMs: Long): String {
        if (pending) resync()
        while (input.available() > 0) input.read()
        pending = true
        output.write((cmd + "\r").toByteArray(Charsets.US_ASCII)); output.flush()
        return readPrompt(timeoutMs, cmd).also { pending = false }
    }

    /**
     * Tras un tiempo agotado hay que volver a un estado conocido antes de seguir, o las respuestas quedan corridas.
     * Un espacio interrumpe lo que esté haciendo el ELM327. Un Enter solo NO sirve: le hace repetir el último comando, justo el que lo colgó.
     */
    private fun resync() {
        repeat(4) { n ->
            output.write(' '.code); output.flush(); Thread.sleep(150L * (n + 1))
            while (input.available() > 0) input.read()
            output.write("ATE0\r".toByteArray(Charsets.US_ASCII)); output.flush()
            val end = System.nanoTime() + 1_200_000_000L
            while (System.nanoTime() < end) if (try { readPrompt(1200, "ATE0").contains("OK") } catch (e: ObdTimeout) { false }) { pending = false; note("Adaptador recuperado, intento ${n + 1}"); return }
        }
        note("El adaptador no se recuperó"); throw AdapterStuck()
    }

    private fun readPrompt(timeoutMs: Long, cmd: String): String {
        val sb = StringBuilder()
        val end = System.nanoTime() + timeoutMs * 1_000_000
        while (System.nanoTime() < end) {
            if (input.available() > 0) {
                val c = input.read()
                if (c < 0) throw IOException("Conexión cerrada")
                if (c == '>'.code) return sb.toString()
                if (c != 0) sb.append(c.toChar())
            } else Thread.sleep(2)
        }
        throw ObdTimeout(cmd, sb.toString())
    }

    override fun close() = onClose()
}
