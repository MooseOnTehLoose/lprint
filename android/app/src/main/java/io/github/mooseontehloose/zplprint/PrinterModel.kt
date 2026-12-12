package io.github.mooseontehloose.zplprint

/** The command language the printer understands. */
enum class PrintLanguage(val label: String) {
    ZPL("ZPL"),
    TSPL("TSPL"),
}

/** A printer the app knows how to drive: which language to send, at what resolution. */
enum class PrinterModel(
    val id: String,
    val label: String,
    val language: PrintLanguage,
    val dpi: Int,
    /** Default print speed in inches per second; 0 leaves it to the printer. */
    val defaultSpeedIps: Int = 0,
) {
    // At its own default speed the D530 Pro leaves white flecks in grays; 2 in/s fixes that.
    PHOMEMO_D530_PRO("d530pro", "Phomemo D530 Pro (TSPL, 300 dpi)", PrintLanguage.TSPL, 300, defaultSpeedIps = 2),
    WESTINGHOUSE_WHTP203E("whtp203e", "Westinghouse WHTP203e (ZPL, 203 dpi)", PrintLanguage.ZPL, 203),
    ZPL_203("zpl_203dpi", "Other ZPL printer, 203 dpi", PrintLanguage.ZPL, 203),
    ZPL_300("zpl_300dpi", "Other ZPL printer, 300 dpi", PrintLanguage.ZPL, 300),
    TSPL_203("tspl_203dpi", "Other TSPL printer, 203 dpi", PrintLanguage.TSPL, 203),
    TSPL_300("tspl_300dpi", "Other TSPL printer, 300 dpi", PrintLanguage.TSPL, 300);

    override fun toString() = label

    companion object {
        val DEFAULT = PHOMEMO_D530_PRO

        /** Speeds LPrint offers, in inches per second (print-speed-supported 1-12 in). */
        val SPEEDS = 1..12

        fun byId(id: String?): PrinterModel? = entries.firstOrNull { it.id == id }

        /**
         * The model to use for a printer that identified as [language] (and
         * [dpi], when it said): [current] if it fits, else the first that does.
         */
        fun bestMatch(current: PrinterModel, language: PrintLanguage, dpi: Int?): PrinterModel {
            fun fits(m: PrinterModel) = m.language == language && (dpi == null || m.dpi == dpi)
            return if (fits(current)) current else entries.firstOrNull(::fits) ?: current
        }
    }
}
