package cl.autoscan.core

import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

class ObdTimeout(cmd: String) : IOException("El adaptador no respondió a $cmd")

interface ObdTransport : Closeable {
    val isDemo: Boolean get() = false
    /** Envía un comando y devuelve todo lo recibido hasta el indicador '>'. */
    @Throws(IOException::class) fun send(cmd: String, timeoutMs: Long): String
}

/** Últimos comandos y respuestas, para revisar un problema. Nunca guarda el VIN. */
class TechLog(private val max: Int = 3000) {
    private val lines = ArrayDeque<String>(); private val t0 = System.nanoTime()
    @Synchronized fun add(cmd: String, reply: String) {
        val private = cmd.startsWith("0902") || cmd.startsWith("22F190")
        val r = if (private) "[VIN oculto]" else reply.replace('\r', ' ').replace('\n', ' ').trim().replace(Regex(" +"), " ")
        lines += "%8d ms  %s -> %s".format((System.nanoTime() - t0) / 1_000_000, cmd, r); while (lines.size > max) lines.removeFirst()
    }
    @Synchronized fun text() = lines.joinToString("\n")
}
class LogTransport(private val t: ObdTransport, private val log: TechLog) : ObdTransport by t {
    override fun send(cmd: String, timeoutMs: Long): String = try { t.send(cmd, timeoutMs).also { log.add(cmd, it) } } catch (e: IOException) { log.add(cmd, "ERROR ${e.message}"); throw e }
}

class StreamTransport(private val input: InputStream, private val output: OutputStream, private val onClose: () -> Unit) : ObdTransport {
    private var pending = false

    override fun send(cmd: String, timeoutMs: Long): String {
        // Tras un tiempo agotado, la respuesta anterior puede llegar tarde: se descarta para no mezclarla.
        if (pending) { output.write('\r'.code); output.flush(); runCatching { readPrompt(1000, "") } }
        while (input.available() > 0) input.read()
        pending = true
        output.write((cmd + "\r").toByteArray(Charsets.US_ASCII)); output.flush()
        return readPrompt(timeoutMs, cmd).also { pending = false }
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
        throw ObdTimeout(cmd)
    }

    override fun close() = onClose()
}
