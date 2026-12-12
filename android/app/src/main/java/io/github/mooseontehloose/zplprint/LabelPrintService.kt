package io.github.mooseontehloose.zplprint

import android.app.PendingIntent
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.print.PrintAttributes
import android.print.PrinterCapabilitiesInfo
import android.print.PrinterId
import android.print.PrinterInfo
import android.printservice.PrintJob
import android.printservice.PrintService
import android.printservice.PrinterDiscoverySession
import android.util.Log
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Android print service: shows the label printer in the system Print dialog,
 * renders each page at the printer's resolution and sends it as ZPL or TSPL
 * over port 9100.
 */
class LabelPrintService : PrintService() {

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val cancelled = ConcurrentHashMap.newKeySet<String>()

    override fun onCreatePrinterDiscoverySession(): PrinterDiscoverySession = Session()

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    override fun onRequestCancelPrintJob(job: PrintJob) {
        job.id?.toString()?.let { cancelled.add(it) }
        job.cancel()
    }

    override fun onPrintJobQueued(job: PrintJob) {
        if (!job.isQueued || !job.start()) return
        val settings = Settings(this)
        val id = job.id.toString()
        val info = job.info
        val attrs = info.attributes
        val media = attrs.mediaSize
        val size = media?.let { m -> LabelSize.ALL.firstOrNull { it.id == m.id } } ?: settings.labelSize
        val landscape = media != null && !media.isPortrait
        val copies = info.copies.coerceAtLeast(1)
        val data: ParcelFileDescriptor? = job.document.data

        if (data == null) {
            job.fail("The print job has no document")
            return
        }

        worker.execute {
            val tmp = File.createTempFile("job", ".pdf", cacheDir)
            val error: String? = try {
                ParcelFileDescriptor.AutoCloseInputStream(data).use { input ->
                    tmp.outputStream().use { input.copyTo(it) }
                }
                val pages = LabelRenderer.renderPdf(tmp, size, settings.dpi, settings.renderOptions(), landscape)
                val labels = List(copies) { pages }.flatten()
                val bytes = settings.encode(labels, size)
                if (id !in cancelled) settings.client().send(bytes)
                null
            } catch (e: Exception) {
                Log.e(TAG, "Print job failed", e)
                e.message ?: e.toString()
            } finally {
                tmp.delete()
            }

            main.post {
                cancelled.remove(id)
                when {
                    job.isCancelled -> Unit
                    error != null -> job.fail(error)
                    else -> job.complete()
                }
            }
        }
    }

    private inner class Session : PrinterDiscoverySession() {
        private val printerId: PrinterId = generatePrinterId(LOCAL_ID)

        override fun onStartPrinterDiscovery(priorityList: MutableList<PrinterId>) {
            addPrinters(listOf(printerInfo(reachable = null)))
        }

        override fun onStopPrinterDiscovery() {}
        override fun onValidatePrinters(printerIds: MutableList<PrinterId>) {}

        override fun onStartPrinterStateTracking(printerId: PrinterId) {
            // Tell the dialog whether the printer answers before the user hits Print.
            val settings = Settings(this@LabelPrintService)
            worker.execute {
                val reachable = settings.isConfigured && runCatching {
                    java.net.Socket().use { it.connect(java.net.InetSocketAddress(settings.host, settings.port), 3000) }
                }.isSuccess
                main.post { if (!isDestroyed) addPrinters(listOf(printerInfo(reachable))) }
            }
        }

        override fun onStopPrinterStateTracking(printerId: PrinterId) {}
        override fun onDestroy() {}

        private fun printerInfo(reachable: Boolean?): PrinterInfo {
            val settings = Settings(this@LabelPrintService)
            val status = when {
                !settings.isConfigured || reachable == false -> PrinterInfo.STATUS_UNAVAILABLE
                else -> PrinterInfo.STATUS_IDLE
            }
            val description = when {
                !settings.isConfigured -> getString(R.string.printer_not_configured)
                reachable == false -> getString(R.string.printer_unreachable, settings.host)
                else -> "${settings.model.label}, ${settings.host}:${settings.port}"
            }

            val caps = PrinterCapabilitiesInfo.Builder(printerId).apply {
                val default = settings.labelSize
                LabelSize.ALL.forEach { addMediaSize(it.toMediaSize(), it == default) }
                val dpi = settings.dpi
                addResolution(PrintAttributes.Resolution("${dpi}dpi", "$dpi dpi", dpi, dpi), true)
                setColorModes(PrintAttributes.COLOR_MODE_MONOCHROME, PrintAttributes.COLOR_MODE_MONOCHROME)
                setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            }.build()

            val settingsIntent = PendingIntent.getActivity(
                this@LabelPrintService, 0,
                Intent(this@LabelPrintService, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE,
            )

            return PrinterInfo.Builder(printerId, getString(R.string.printer_name), status)
                .setDescription(description)
                .setCapabilities(caps)
                .setInfoIntent(settingsIntent)
                .build()
        }
    }

    companion object {
        private const val TAG = "LabelPrintService"
        private const val LOCAL_ID = "zpl-socket"
    }
}
