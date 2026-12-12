package io.github.mooseontehloose.zplprint

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrinterTest {

    @Test
    fun zplHostIdentification() {
        val id = PrinterClient.parseIdentification("\u0002WHTP203E,V1.036,8,128KB,\u0003\r\n")
        assertEquals(PrintLanguage.ZPL, id.language)
        assertEquals(203, id.dpi)
        assertEquals("WHTP203E,V1.036,8,128KB,", id.reply)
        assertEquals(300, PrinterClient.parseIdentification("\u0002ZT411,V1,12,8MB,\u0003").dpi)
    }

    @Test
    fun tsplAnswersCmdError() {
        // What the Phomemo D530 Pro sends back, sometimes after a status line
        // left over from an earlier connection.
        val reply = "SSSGETPRINTING:DONE\r\nCmd error:~HI\r\n"
        assertTrue(PrinterClient.replyComplete(reply))
        assertFalse(PrinterClient.replyComplete("Cmd error:~H"))
        assertFalse(PrinterClient.replyComplete("SSSGETPRINTING:DONE\r\n"))
        val id = PrinterClient.parseIdentification(reply)
        assertEquals(PrintLanguage.TSPL, id.language)
        assertEquals(null, id.dpi)
        assertEquals("Cmd error:~HI", id.reply)
    }

    @Test
    fun noAnswer() {
        assertEquals(null, PrinterClient.parseIdentification("").language)
    }

    @Test
    fun modelMatching() {
        val d530 = PrinterModel.PHOMEMO_D530_PRO
        val whtp = PrinterModel.WESTINGHOUSE_WHTP203E
        assertEquals(d530, PrinterModel.bestMatch(d530, PrintLanguage.TSPL, null))
        assertEquals(d530, PrinterModel.bestMatch(whtp, PrintLanguage.TSPL, null))
        assertEquals(whtp, PrinterModel.bestMatch(d530, PrintLanguage.ZPL, 203))
        assertEquals(PrinterModel.ZPL_300, PrinterModel.bestMatch(d530, PrintLanguage.ZPL, 300))
        assertEquals(PrinterModel.TSPL_203, PrinterModel.bestMatch(PrinterModel.TSPL_203, PrintLanguage.TSPL, null))
    }

    @Test
    fun onlyTheD530ProSlowsDownByDefault() {
        assertEquals(2, PrinterModel.PHOMEMO_D530_PRO.defaultSpeedIps)
        PrinterModel.entries.filter { it != PrinterModel.PHOMEMO_D530_PRO }
            .forEach { assertEquals(it.label, 0, it.defaultSpeedIps) }
    }

    @Test
    fun darknessPercentKeepsOldZplSettings() {
        for (sd in 0..30) assertEquals("~SD$sd", sd, Settings.zplDarkness(Settings.percentFromZplDarkness(sd)))
        assertEquals(50, Settings.percentFromZplDarkness(15))
        assertEquals(15, Settings.zplDarkness(50))
    }

    @Test
    fun labelSizesAtBothResolutions() {
        val s = LabelSize.DEFAULT
        assertEquals(812, s.widthDots(203))
        assertEquals(1218, s.heightDots(203))
        assertEquals(1200, s.widthDots(300))
        assertEquals(1800, s.heightDots(300))
        assertEquals(10160, s.widthPwg)
        assertEquals(15240, s.lengthPwg)
    }
}
