package io.github.mooseontehloose.zplprint.zpl

import io.github.mooseontehloose.zplprint.raster.MonoBitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class ZplEncoderTest {

    private fun run(ch: Char, count: Int) =
        ByteArrayOutputStream().also { ZplEncoder.writeRun(ch.code.toByte(), count, it) }.toString(Charsets.US_ASCII)

    private fun row(hex: String) =
        ByteArrayOutputStream().also { ZplEncoder.writeCompressedRow(hex.toByteArray(), it) }.toString(Charsets.US_ASCII)

    @Test
    fun runLengths() {
        assertEquals("F", run('F', 1))
        assertEquals("HF", run('F', 2))
        assertEquals("YF", run('F', 19))
        assertEquals("gF", run('F', 20))
        assertEquals("gGF", run('F', 21))
        assertEquals("yYF", run('F', 399))
        assertEquals("zF", run('F', 400))
        assertEquals("zgGF", run('F', 421))
        assertEquals("zzF", run('F', 800))
    }

    @Test
    fun rows() {
        // Trailing zeros become "," (with an odd one kept explicit).
        assertEquals("JF,", row("FFFF" + "0".repeat(200)))
        assertEquals("F0", row("F0"))
        assertEquals("F0,", row("F000"))
        assertEquals(",", row("0".repeat(204)))
        // Leading zeros are a normal run.
        assertEquals("I0F", row("000F"))
    }

    @Test
    fun blank4x6LabelMatchesLPrint() {
        // 4x6 at 203 dpi: 812 x 1218 dots, 102 bytes per row, like LPrint's
        // zpl_4inch-203dpi-dt driver with its default darkness of 50%.
        val zpl = String(ZplEncoder.encodeJob(listOf(MonoBitmap(812, 1218))), Charsets.US_ASCII)
        val expected = "^MMT,Y\n~SD15\n" +
            "^XA\n^POI\n^PW812\n^LH0,0\n^LT0\n^MNM\n^MTD\n^PQ1, 0, 0, N\n" +
            "^FO0,0^GFA,124236,124236,102," + "," + ":".repeat(1217) +
            "^FS\n^XZ\n"
        assertEquals(expected, zpl)
    }

    @Test
    fun speedGoesAfterMediaTypeAsInLPrint() {
        val zpl = String(ZplEncoder.encodeJob(listOf(MonoBitmap(8, 1)), ZplOptions(speedIps = 3)), Charsets.US_ASCII)
        assertTrue(zpl, zpl.contains("^MTD\n^PR3,3,3\n^PQ1, 0, 0, N\n"))
        val noSpeed = String(ZplEncoder.encodeJob(listOf(MonoBitmap(8, 1))), Charsets.US_ASCII)
        assertTrue(noSpeed, !noSpeed.contains("^PR"))
    }

    @Test
    fun repeatedRowsUseColon() {
        val bmp = MonoBitmap(16, 3)
        for (y in 0 until 3) for (x in 0 until 8) bmp.setBlack(x, y)
        val zpl = String(ZplEncoder.encodeJob(listOf(bmp), ZplOptions(darkness = 30, rotate180 = false)), Charsets.US_ASCII)
        assertTrue(zpl, zpl.startsWith("^MMT,Y\n~SD30\n^XA\n^PON\n^PW16\n"))
        assertTrue(zpl, zpl.contains("^GFA,6,6,2,HF,::^FS\n^XZ\n"))
    }
}
