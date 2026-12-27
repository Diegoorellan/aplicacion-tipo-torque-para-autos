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
