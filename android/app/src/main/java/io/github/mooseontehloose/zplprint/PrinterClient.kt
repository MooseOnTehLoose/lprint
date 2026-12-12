package io.github.mooseontehloose.zplprint

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException

/** Raw TCP ("socket://host:9100") connection to the label printer. */
class PrinterClient(private val host: String, private val port: Int = 9100) {

    /** Sends a complete job. Throws IOException if the printer can't be reached. */
    fun send(data: ByteArray) {
        connect().use { socket ->
            val out = socket.getOutputStream()
            var off = 0
            while (off < data.size) {
                val n = minOf(CHUNK, data.size - off)
                out.write(data, off, n)
                off += n
            }
            out.flush()
            // Half-close and give the printer a moment to take the last bytes,
            // so closing the socket can't cut the job short.
            socket.shutdownOutput()
            drain(socket, 1500)
        }
    }

    /** What a printer said when asked to identify itself. */
    data class Identification(
        /** The language it seems to speak, or null if it didn't answer. */
        val language: PrintLanguage?,
        /** Its resolution, if it said (ZPL printers do). */
        val dpi: Int?,
        /** Its reply, for showing to the user. */
        val reply: String,
    )

    /**
     * Sends ZPL's ~HI (host identification) and works out the printer's
     * language from the answer. A ZPL printer answers
     * <STX>MODEL,VERSION,DPMM,MEMORY,OPTIONS<ETX>. A TSPL printer such as
     * the Phomemo D530 Pro answers "Cmd error:~HI" to a line it doesn't
     * know, and prints nothing.
     */
    fun identify(): Identification {
        connect().use { socket ->
            socket.getOutputStream().apply { write("~HI\n".toByteArray(Charsets.US_ASCII)); flush() }
            val reply = drain(socket, 3000) { replyComplete(it) }.toString(Charsets.US_ASCII)
            return parseIdentification(reply)
        }
    }

    private fun connect(): Socket {
        if (host.isBlank()) throw IOException("No printer address is set")
        val socket = Socket()
        try {
            socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
            socket.soTimeout = 10_000
        } catch (e: IOException) {
            socket.close()
            throw IOException("Can't reach the printer at $host:$port (${e.message})", e)
        }
        return socket
    }

    /** Reads whatever the printer sends until EOF, a timeout, or [done] says the reply is complete. */
    private fun drain(socket: Socket, timeoutMs: Int, done: (String) -> Boolean = { false }): ByteArray {
        val reply = ByteArrayOutputStream()
        socket.soTimeout = timeoutMs
        val buf = ByteArray(1024)
        try {
            val input = socket.getInputStream()
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                reply.write(buf, 0, n)
                if (done(reply.toByteArray().toString(Charsets.US_ASCII))) break
            }
        } catch (_: SocketTimeoutException) {
        } catch (_: IOException) {
        }
        return reply.toByteArray()
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 5000
        private const val CHUNK = 8192
        private const val STX = '\u0002'
        private const val ETX = '\u0003'
        private const val TSPL_ERROR = "Cmd error:"

        internal fun replyComplete(reply: String): Boolean =
            ETX in reply || reply.substringAfter(TSPL_ERROR, "").contains('\n')

        internal fun parseIdentification(reply: String): Identification {
            val stx = reply.indexOf(STX)
            val etx = reply.indexOf(ETX, maxOf(stx, 0))
            if (stx >= 0 && etx > stx) {
                val hi = reply.substring(stx + 1, etx).trim()
                // DPMM is dots per millimeter: 8 is 203 dpi, 12 is 300 dpi.
                val dpi = when (hi.split(',').getOrNull(2)?.trim()) {
                    "8" -> 203
                    "12" -> 300
                    else -> null
                }
                return Identification(PrintLanguage.ZPL, dpi, hi)
            }
            val error = reply.indexOf(TSPL_ERROR)
            if (error >= 0) {
                return Identification(PrintLanguage.TSPL, null, reply.substring(error).lineSequence().first().trim())
            }
            return Identification(null, null, reply.trim())
        }
    }
}
