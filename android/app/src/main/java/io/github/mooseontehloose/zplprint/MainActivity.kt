package io.github.mooseontehloose.zplprint

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.WindowInsets
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import io.github.mooseontehloose.zplprint.raster.MonoBitmap
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private lateinit var settings: Settings
    private lateinit var status: TextView
    private val worker = Executors.newSingleThreadExecutor()
    private var sharedUri: Uri? = null
    private val buttons = mutableListOf<Button>()
    private lateinit var modelSpinner: Spinner
    private lateinit var rotate180: CheckBox
    private lateinit var speedSpinner: Spinner
    private val speedChoices = listOf(0) + PrinterModel.SPEEDS.toList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        settings = Settings(this)
        status = findViewById(R.id.status)

        // Keep content clear of the status and navigation bars (edge-to-edge).
        findViewById<View>(R.id.root).setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsets.CONSUMED
        }

        bindSettings()

        buttons += button(R.id.check) { checkPrinter() }
        buttons += button(R.id.test_label) { printTestLabel() }
        buttons += button(R.id.pick_file) {
            startActivityForResult(
                Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/pdf", "image/*"))
                },
                REQUEST_PICK,
            )
        }
        buttons += button(R.id.print_shared) { sharedUri?.let { printUri(it) } }
        button(R.id.print_settings) {
            startActivity(Intent(android.provider.Settings.ACTION_PRINT_SETTINGS))
        }

        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_PICK && resultCode == RESULT_OK) data?.data?.let { printUri(it) }
    }

    @Suppress("DEPRECATION") // the typed getParcelableExtra() needs API 33
    private fun handleIntent(intent: Intent?) {
        val uri: Uri? = when (intent?.action) {
            Intent.ACTION_SEND -> intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            Intent.ACTION_VIEW -> intent.data
            else -> null
        }
        sharedUri = uri
        findViewById<View>(R.id.shared_panel).visibility = if (uri != null) View.VISIBLE else View.GONE
        if (uri != null) findViewById<TextView>(R.id.shared_name).text = displayName(uri)
    }

    private fun bindSettings() {
        val host = findViewById<EditText>(R.id.host)
        val port = findViewById<EditText>(R.id.port)
        host.setText(settings.host)
        port.setText(settings.port.toString())
        host.afterChange { settings.host = it }
        port.afterChange { it.toIntOrNull()?.takeIf { p -> p in 1..65535 }?.let { p -> settings.port = p } }

        modelSpinner = findViewById(R.id.model)
        modelSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, PrinterModel.entries)
        modelSpinner.setSelection(PrinterModel.entries.indexOf(settings.model))
        modelSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                settings.model = PrinterModel.entries[position]
                showRotate180()
                showSpeed()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val spinner = findViewById<Spinner>(R.id.label_size)
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, LabelSize.ALL)
        spinner.setSelection(LabelSize.ALL.indexOf(settings.labelSize))
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                settings.labelSize = LabelSize.ALL[position]
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val darknessLabel = findViewById<TextView>(R.id.darkness_label)
        val darkness = findViewById<SeekBar>(R.id.darkness)
        darkness.progress = settings.darknessPercent
        darknessLabel.text = getString(R.string.darkness, settings.darknessPercent)
        darkness.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                settings.darknessPercent = progress
                darknessLabel.text = getString(R.string.darkness, progress)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        checkbox(R.id.trim, settings.trimMargins) { settings.trimMargins = it }
        checkbox(R.id.auto_rotate, settings.autoRotate) { settings.autoRotate = it }
        speedSpinner = findViewById(R.id.speed)
        speedSpinner.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item,
            speedChoices.map { if (it == 0) getString(R.string.speed_default) else getString(R.string.speed_ips, it) },
        )
        showSpeed()
        speedSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                settings.speedIps = speedChoices[position]
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        rotate180 = findViewById(R.id.rotate180)
        showRotate180()
        rotate180.setOnCheckedChangeListener { _, checked -> settings.rotate180 = checked }
    }

    /** Speed is saved per printer model, so show the current model's. */
    private fun showSpeed() {
        speedSpinner.setSelection(speedChoices.indexOf(settings.speedIps).coerceAtLeast(0))
    }

    /** Upside-down printing is saved per language, so show the current model's. */
    private fun showRotate180() {
        rotate180.text = getString(
            if (settings.model.language == PrintLanguage.ZPL) R.string.rotate180_zpl else R.string.rotate180_tspl,
        )
        rotate180.isChecked = settings.rotate180
    }

    private fun checkPrinter() = runInBackground("Contacting ${settings.host}:${settings.port}…") {
        val id = settings.client().identify()
        val language = id.language
            ?: return@runInBackground "Connected, but the printer didn't answer, so its language is unknown. " +
                "It may still print as ${settings.model.label}."
        val heard = when (language) {
            PrintLanguage.ZPL -> "It speaks ZPL and says: ${id.reply}"
            PrintLanguage.TSPL -> "It speaks TSPL (it answered ZPL's ~HI with \"${id.reply}\")."
        }
        val current = settings.model
        val best = PrinterModel.bestMatch(current, language, id.dpi)
        if (best == current) {
            "Connected. $heard Printing as ${current.label}."
        } else {
            settings.model = best
            runOnUiThread { modelSpinner.setSelection(PrinterModel.entries.indexOf(best)) }
            "Connected. $heard Switched the printer model to ${best.label}."
        }
    }

    private fun printTestLabel() {
        val size = settings.labelSize
        val host = settings.host
        val model = settings.model
        runInBackground("Printing a test label…") {
            send(listOf(testLabel(size, model, host)), size)
            "Sent a ${size.label} test label."
        }
    }

    private fun printUri(uri: Uri) {
        val size = settings.labelSize
        runInBackground("Printing ${displayName(uri)}…") {
            val labels = LabelRenderer.renderUri(contentResolver, uri, cacheDir, size, settings.dpi, settings.renderOptions())
            send(labels, size)
            "Sent ${labels.size} label(s) to the printer."
        }
    }

    private fun send(labels: List<MonoBitmap>, size: LabelSize) {
        settings.client().send(settings.encode(labels, size))
    }

    private fun runInBackground(start: String, task: () -> String) {
        if (!settings.isConfigured) {
            status.text = getString(R.string.printer_not_configured)
            return
        }
        status.text = start
        buttons.forEach { it.isEnabled = false }
        worker.execute {
            val message = try {
                task()
            } catch (e: Exception) {
                "Failed: ${e.message ?: e}"
            }
            runOnUiThread {
                status.text = message
                buttons.forEach { it.isEnabled = true }
            }
        }
    }

    /** A label with a border, text, a gray ramp and an arrow showing which way is up. */
    private fun testLabel(size: LabelSize, model: PrinterModel, host: String): MonoBitmap {
        val w = size.widthDots(model.dpi)
        val h = size.heightDots(model.dpi)
        val dot = model.dpi / 203f   // keep the border and margins the same size at any dpi
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 6f * dot
        canvas.drawRect(8f * dot, 8f * dot, w - 8f * dot, h - 8f * dot, paint)
        paint.style = Paint.Style.FILL

        val text = h / 14f
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = text
        val margin = 30f * dot
        canvas.drawText("▲ TOP", margin, margin + text, paint)
        paint.typeface = Typeface.DEFAULT
        paint.textSize = text * 0.6f
        val lines = listOf(
            "Label Print test",
            model.label,
            size.label + " at ${model.dpi} dpi",
            "Printer $host",
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date()),
        )
        lines.forEachIndexed { i, line -> canvas.drawText(line, margin, margin + text * (2.2f + i * 0.8f), paint) }

        // Gray ramp, to check darkness and dithering.
        val rampTop = margin + text * (2.2f + lines.size * 0.8f)
        val rampHeight = text * 0.9f
        if (rampTop + rampHeight < h - margin) {
            val steps = 10
            val stepWidth = (w - 2 * margin) / steps
            for (i in 0 until steps) {
                val g = 255 - 255 * (i + 1) / steps
                paint.color = Color.rgb(g, g, g)
                canvas.drawRect(margin + i * stepWidth, rampTop, margin + (i + 1) * stepWidth, rampTop + rampHeight, paint)
            }
        }

        val label = LabelRenderer.render(
            LabelRenderer.ImageSource(bitmap), size, model.dpi,
            LabelRenderer.Options(trimMargins = false, autoRotate = false),
        )
        bitmap.recycle()
        return label
    }

    private fun displayName(uri: Uri): String =
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment ?: "file"

    private fun button(id: Int, onClick: () -> Unit): Button =
        findViewById<Button>(id).apply { setOnClickListener { onClick() } }

    private fun checkbox(id: Int, value: Boolean, onChange: (Boolean) -> Unit) {
        findViewById<CheckBox>(id).apply {
            isChecked = value
            setOnCheckedChangeListener { _, checked -> onChange(checked) }
        }
    }

    private fun EditText.afterChange(onChange: (String) -> Unit) = addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        override fun afterTextChanged(s: Editable?) = onChange(s.toString())
    })

    companion object {
        private const val REQUEST_PICK = 1
    }
}
