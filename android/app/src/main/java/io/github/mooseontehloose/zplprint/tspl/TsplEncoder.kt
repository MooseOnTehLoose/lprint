package io.github.mooseontehloose.zplprint.tspl

import io.github.mooseontehloose.zplprint.raster.MonoBitmap
import java.io.ByteArrayOutputStream

data class TsplOptions(
    /** Label width and length in hundredths of a millimeter (PWG units). */
    val widthPwg: Int,
    val lengthPwg: Int,
    /** LPrint darkness, 0-100 %. Sent as DENSITY 0-15; LPrint's default 50 % is 8. */
    val darknessPercent: Int = 50,
    /** Print upside down (DIRECTION 180,0). LPrint sends DIRECTION 0,0 for portrait jobs. */
    val rotate180: Boolean = false,
    val tracking: Tracking = Tracking.GAP,
    /**
     * Print speed in inches per second (SPEED); 0 leaves it to the printer,
     * as LPrint does by default. Slower printing gives the D530 Pro fewer
     * white flecks in grays.
     */
    val speedIps: Int = 0,
) {
    enum class Tracking { GAP, MARK, CONTINUOUS }
}

/**
 * Builds TSPL for label bitmaps, byte for byte the way LPrint's tspl_203dpi
 * and tspl_300dpi drivers do (lprint-tspl.c): each label is a SIZE/DIRECTION/
 * GAP/DENSITY header, CLS, an uncompressed BITMAP and PRINT 1,1.
 */
object TsplEncoder {

    /** The whole job. TSPL has no job-level commands, so this is just each label in turn. */
    fun encodeJob(labels: List<MonoBitmap>, options: TsplOptions): ByteArray {
        val out = ByteArrayOutputStream()
        for (label in labels) encodeLabel(label, options, out)
        return out.toByteArray()
    }

    /** lprint_tspl_rstartpage(): the label setup, up to the start of the bitmap data. */
    fun labelHeader(label: MonoBitmap, options: TsplOptions): String {
        val darkness = options.darknessPercent.coerceIn(0, 100)
        val sb = StringBuilder()
        sb.append("SIZE ${pwgToMm(options.widthPwg)} mm,${pwgToMm(options.lengthPwg)} mm\n")
        sb.append(if (options.rotate180) "DIRECTION 180,0\n" else "DIRECTION 0,0\n")
        sb.append(
            when (options.tracking) {
                TsplOptions.Tracking.CONTINUOUS -> "GAP 0 mm,0 mm\n"
                TsplOptions.Tracking.MARK -> "BLINE 3 mm,0 mm\n"
                TsplOptions.Tracking.GAP -> "GAP 3 mm,0 mm\n"
            },
        )
        sb.append("DENSITY ${(darkness * 15 + 50) / 100}\n")
        if (options.speedIps > 0) sb.append("SPEED ${options.speedIps}\n")
        sb.append("CLS\n")
        sb.append("BITMAP 0,0,${label.bytesPerRow},${label.height},1,")
        return sb.toString()
    }

    /** One label: header, bitmap rows, then lprint_tspl_rendpage()'s PRINT. */
    fun encodeLabel(label: MonoBitmap, options: TsplOptions, out: ByteArrayOutputStream) {
        out.ascii(labelHeader(label, options))
        // TSPL bitmaps use 1 for white and 0 for black (LPrint dithers with
        // a white output value of 255), so invert. Padding bits at the end of
        // a row become 1, white, as in lprintDitherLine().
        val row = ByteArray(label.bytesPerRow)
        for (y in 0 until label.height) {
            val start = y * label.bytesPerRow
            for (i in row.indices) row[i] = label.data[start + i].toInt().inv().toByte()
            out.write(row)
        }
        out.ascii("PRINT 1,1\n")
    }

    /** LPRINT_PWG_TO_MM(): hundredths of a millimeter to whole millimeters, rounded. */
    fun pwgToMm(pwg: Int): Int = (pwg + 50) / 100

    private fun ByteArrayOutputStream.ascii(s: String) = write(s.toByteArray(Charsets.US_ASCII))
}
