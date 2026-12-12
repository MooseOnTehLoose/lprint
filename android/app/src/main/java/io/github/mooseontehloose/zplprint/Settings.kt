package io.github.mooseontehloose.zplprint

import android.content.Context
import io.github.mooseontehloose.zplprint.raster.MonoBitmap
import io.github.mooseontehloose.zplprint.tspl.TsplEncoder
import io.github.mooseontehloose.zplprint.tspl.TsplOptions
import io.github.mooseontehloose.zplprint.zpl.ZplEncoder
import io.github.mooseontehloose.zplprint.zpl.ZplOptions

/** The app's saved settings. */
class Settings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var host: String
        get() = prefs.getString("host", "")!!
        set(v) = prefs.edit().putString("host", v.trim()).apply()

    var port: Int
        get() = prefs.getInt("port", 9100)
        set(v) = prefs.edit().putInt("port", v).apply()

    var model: PrinterModel
        get() = PrinterModel.byId(prefs.getString("model", null)) ?: PrinterModel.DEFAULT
        set(v) = prefs.edit().putString("model", v.id).apply()

    val dpi: Int get() = model.dpi

    /**
     * Darkness as LPrint has it, 0-100 % (default 50). Version 1 of the app
     * stored the ZPL ~SD value, 0-30, as "darkness"; that is carried over.
     */
    var darknessPercent: Int
        get() = when {
            prefs.contains("darknessPercent") -> prefs.getInt("darknessPercent", 50)
            prefs.contains("darkness") -> percentFromZplDarkness(prefs.getInt("darkness", 15))
            else -> 50
        }
        set(v) = prefs.edit().putInt("darknessPercent", v.coerceIn(0, 100)).apply()

    /**
     * Print upside down, kept per language: LPrint prints ZPL upside down
     * (^POI) but TSPL the right way up (DIRECTION 0,0).
     */
    var rotate180: Boolean
        get() = prefs.getBoolean(rotateKey(), model.language == PrintLanguage.ZPL)
        set(v) = prefs.edit().putBoolean(rotateKey(), v).apply()

    // "rotate180" is version 1's key, from when the app only spoke ZPL.
    private fun rotateKey() = if (model.language == PrintLanguage.ZPL) "rotate180" else "rotate180_tspl"

    /** Print speed in inches per second for the current model; 0 leaves it to the printer. */
    var speedIps: Int
        get() = prefs.getInt("speed_${model.id}", model.defaultSpeedIps)
        set(v) = prefs.edit().putInt("speed_${model.id}", if (v in PrinterModel.SPEEDS) v else 0).apply()

    /** Crop white space around the content and enlarge it to fill the label. */
    var trimMargins: Boolean
        get() = prefs.getBoolean("trim", true)
        set(v) = prefs.edit().putBoolean("trim", v).apply()

    /** Turn landscape content sideways when that makes it bigger on the label. */
    var autoRotate: Boolean
        get() = prefs.getBoolean("autoRotate", true)
        set(v) = prefs.edit().putBoolean("autoRotate", v).apply()

    var labelSize: LabelSize
        get() = LabelSize.byId(prefs.getString("labelSize", null))
        set(v) = prefs.edit().putString("labelSize", v.id).apply()

    val isConfigured: Boolean get() = host.isNotEmpty()

    fun client() = PrinterClient(host, port)

    fun renderOptions() = LabelRenderer.Options(trimMargins = trimMargins, autoRotate = autoRotate)

    /** The print job for [labels] (rendered at [dpi] for [size]) in the printer's language. */
    fun encode(labels: List<MonoBitmap>, size: LabelSize): ByteArray = when (model.language) {
        PrintLanguage.ZPL -> ZplEncoder.encodeJob(
            labels,
            ZplOptions(darkness = zplDarkness(darknessPercent), rotate180 = rotate180, speedIps = speedIps),
        )
        PrintLanguage.TSPL -> TsplEncoder.encodeJob(
            labels,
            TsplOptions(
                widthPwg = size.widthPwg,
                lengthPwg = size.lengthPwg,
                darknessPercent = darknessPercent,
                rotate180 = rotate180,
                speedIps = speedIps,
            ),
        )
    }

    companion object {
        /** LPrint's ZPL darkness: ~SD is 30 * percent / 100. */
        fun zplDarkness(percent: Int): Int = 30 * percent.coerceIn(0, 100) / 100

        /** The smallest percentage that gives ZPL darkness [sd], so old settings print the same. */
        fun percentFromZplDarkness(sd: Int): Int = (sd.coerceIn(0, 30) * 100 + 29) / 30
    }
}
