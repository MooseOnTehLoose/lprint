package io.github.mooseontehloose.zplprint.tspl

import io.github.mooseontehloose.zplprint.raster.MonoBitmap
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Expected bytes follow lprint-tspl.c (rstartpage, rwriteline, rendpage) with
 * the defaults LPrint used for the Phomemo D530 Pro (driver tspl_300dpi, 4x6
 * labels, gap tracking, darkness 50 %, portrait), which printed correctly.
 */
class TsplEncoderTest {

    private fun ascii(s: String) = s.toByteArray(Charsets.US_ASCII)

    @Test
    fun blank4x6At300DpiMatchesLPrint() {
        // 4x6 in = 10160 x 15240 hundredths of a mm; 1200 x 1800 dots at 300 dpi.
        val label = MonoBitmap(1200, 1800)
        val job = TsplEncoder.encodeJob(listOf(label), TsplOptions(widthPwg = 10160, lengthPwg = 15240))
        val expected = ascii(
            "SIZE 102 mm,152 mm\nDIRECTION 0,0\nGAP 3 mm,0 mm\nDENSITY 8\nCLS\nBITMAP 0,0,150,1800,1,",
        ) + ByteArray(150 * 1800) { 0xFF.toByte() } + ascii("PRINT 1,1\n")
        assertArrayEquals(expected, job)
    }

    @Test
    fun blackIsZeroAndRowPaddingIsWhite() {
        // 10 dots wide: 2 bytes per row, the last 6 bits are padding.
        val label = MonoBitmap(10, 2)
        label.setBlack(0, 0)
        label.setBlack(9, 0)
        for (x in 0 until 10) label.setBlack(x, 1)
        val job = TsplEncoder.encodeJob(listOf(label), TsplOptions(widthPwg = 2540, lengthPwg = 1270))
        val header = ascii("SIZE 25 mm,13 mm\nDIRECTION 0,0\nGAP 3 mm,0 mm\nDENSITY 8\nCLS\nBITMAP 0,0,2,2,1,")
        val rows = byteArrayOf(0x7F, 0xBF.toByte(), 0x00, 0x3F)
        assertArrayEquals(header + rows + ascii("PRINT 1,1\n"), job)
    }

    @Test
    fun eachLabelIsItsOwnPage() {
        val job = String(
            TsplEncoder.encodeJob(List(3) { MonoBitmap(8, 1) }, TsplOptions(widthPwg = 2540, lengthPwg = 2540)),
            Charsets.ISO_8859_1,
        )
        assertEquals(3, Regex("SIZE 25 mm,25 mm\n").findAll(job).count())
        assertEquals(3, Regex("PRINT 1,1\n").findAll(job).count())
    }

    @Test
    fun densityDirectionAndTracking() {
        fun header(o: TsplOptions) = TsplEncoder.labelHeader(MonoBitmap(8, 1), o)
        val base = TsplOptions(widthPwg = 10160, lengthPwg = 15240)
        // DENSITY is (darkness * 15 + 50) / 100, as in LPrint.
        assertEquals(true, header(base.copy(darknessPercent = 0)).contains("DENSITY 0\n"))
        assertEquals(true, header(base.copy(darknessPercent = 100)).contains("DENSITY 15\n"))
        assertEquals(true, header(base.copy(darknessPercent = 70)).contains("DENSITY 11\n"))
        assertEquals(true, header(base.copy(darknessPercent = 250)).contains("DENSITY 15\n"))
        assertEquals(true, header(base.copy(rotate180 = true)).contains("DIRECTION 180,0\n"))
        assertEquals(true, header(base.copy(tracking = TsplOptions.Tracking.MARK)).contains("BLINE 3 mm,0 mm\n"))
        assertEquals(true, header(base.copy(tracking = TsplOptions.Tracking.CONTINUOUS)).contains("GAP 0 mm,0 mm\n"))
    }

    @Test
    fun speedFollowsDensityAsInLPrint() {
        // lprint_tspl_rstartpage(): SPEED (print-speed / 2540) only when set.
        val header = TsplEncoder.labelHeader(
            MonoBitmap(1200, 1800),
            TsplOptions(widthPwg = 10160, lengthPwg = 15240, speedIps = 2),
        )
        assertEquals(
            "SIZE 102 mm,152 mm\nDIRECTION 0,0\nGAP 3 mm,0 mm\nDENSITY 8\nSPEED 2\nCLS\nBITMAP 0,0,150,1800,1,",
            header,
        )
    }

    @Test
    fun pwgToMmRoundsLikeLPrint() {
        assertEquals(102, TsplEncoder.pwgToMm(10160))
        assertEquals(152, TsplEncoder.pwgToMm(15240))
        assertEquals(57, TsplEncoder.pwgToMm(5715))
        assertEquals(32, TsplEncoder.pwgToMm(3175))
    }
}
