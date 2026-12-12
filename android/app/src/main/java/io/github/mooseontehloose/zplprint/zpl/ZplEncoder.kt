package io.github.mooseontehloose.zplprint.zpl

import io.github.mooseontehloose.zplprint.raster.MonoBitmap
import java.io.ByteArrayOutputStream

data class ZplOptions(
    /** ZPL darkness, 0-30 (~SD). LPrint's default darkness of 50% is 15. */
    val darkness: Int = 15,
    /** Print upside down (^POI), as LPrint does for every ZPL printer. */
    val rotate180: Boolean = true,
    /** Direct thermal (^MTD) rather than thermal transfer (^MTT). */
    val directThermal: Boolean = true,
    /** Print speed in inches per second (^PR); 0 leaves it to the printer, as LPrint does by default. */
    val speedIps: Int = 0,
)

/**
 * Builds ZPL for label bitmaps, byte for byte the way the WHTP203e fork of
 * LPrint does (lprint-zpl.c): each label is sent inline with ^GFA using ZPL
 * ASCII compression, so nothing is stored in the printer's small RAM.
 */
object ZplEncoder {
    private val HEX = "0123456789ABCDEF".toByteArray(Charsets.US_ASCII)

    /** The whole job: start-of-job commands, then each label in turn. */
    fun encodeJob(labels: List<MonoBitmap>, options: ZplOptions = ZplOptions()): ByteArray {
        val out = ByteArrayOutputStream()
        out.ascii(jobHeader(options))
        for (label in labels) encodeLabel(label, options, out)
        return out.toByteArray()
    }

    /** lprint_zpl_rstartjob(): tear-off mode and darkness. */
    fun jobHeader(options: ZplOptions): String =
        "^MMT,Y\n~SD%02d\n".format(options.darkness.coerceIn(0, 30))

    /** lprint_zpl_rstartpage(), rwriteline() and rendpage() for one label. */
    fun encodeLabel(label: MonoBitmap, options: ZplOptions, out: ByteArrayOutputStream) {
        val total = label.bytesPerRow * label.height

        out.ascii("^XA\n")
        out.ascii(if (options.rotate180) "^POI\n" else "^PON\n")
        out.ascii("^PW${label.width}\n^LH0,0\n^LT0\n")
        // LPrint sends ^MNM for "gap" media tracking (it only special-cases
        // continuous and web), and that is what works on the WHTP203e today.
        out.ascii("^MNM\n")
        out.ascii(if (options.directThermal) "^MTD\n" else "^MTT\n")
        if (options.speedIps > 0) out.ascii("^PR${options.speedIps},${options.speedIps},${options.speedIps}\n")
        out.ascii("^PQ1, 0, 0, N\n")
        out.ascii("^FO0,0^GFA,$total,$total,${label.bytesPerRow},")

        val hex = ByteArray(label.bytesPerRow * 2)
        for (y in 0 until label.height) {
            val start = y * label.bytesPerRow
            if (y > 0 && rowEquals(label.data, start, start - label.bytesPerRow, label.bytesPerRow)) {
                out.write(':'.code)
                continue
            }
            for (i in 0 until label.bytesPerRow) {
                val b = label.data[start + i].toInt() and 0xFF
                hex[2 * i] = HEX[b ushr 4]
                hex[2 * i + 1] = HEX[b and 15]
            }
            writeCompressedRow(hex, out)
        }

        out.ascii("^FS\n^XZ\n")
    }

    /** ZPL ASCII compression of one row of hex digits. */
    internal fun writeCompressedRow(hex: ByteArray, out: ByteArrayOutputStream) {
        var repeatChar = hex[0]
        var repeatCount = 1
        for (i in 1 until hex.size) {
            if (hex[i] == repeatChar) {
                repeatCount++
            } else {
                writeRun(repeatChar, repeatCount, out)
                repeatChar = hex[i]
                repeatCount = 1
            }
        }

        if (repeatChar == '0'.code.toByte()) {
            // Zeros to the end of the row: "," fills them in. Keep an odd
            // zero explicit, as LPrint does.
            if (repeatCount and 1 != 0) {
                repeatCount--
                out.write('0'.code)
            }
            if (repeatCount > 0) out.write(','.code)
        } else {
            writeRun(repeatChar, repeatCount, out)
        }
    }

    /** One run: 'z' = 400, 'g'..'y' = 20..380, 'G'..'Y' = 1..19, then the digit. */
    internal fun writeRun(ch: Byte, count: Int, out: ByteArrayOutputStream) {
        var n = count
        if (n > 1) {
            while (n >= 400) {
                n -= 400
                out.write('z'.code)
            }
            if (n >= 20) {
                out.write('f'.code + n / 20)
                n %= 20
            }
            if (n > 0) out.write('F'.code + n)
        }
        out.write(ch.toInt())
    }

    private fun rowEquals(data: ByteArray, a: Int, b: Int, len: Int): Boolean {
        for (i in 0 until len) if (data[a + i] != data[b + i]) return false
        return true
    }

    private fun ByteArrayOutputStream.ascii(s: String) = write(s.toByteArray(Charsets.US_ASCII))
}
