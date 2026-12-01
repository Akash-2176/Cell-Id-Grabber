package com.project.cellidgrabber

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.snackbar.Snackbar
import java.util.Locale

class MainActivity : AppCompatActivity() {

    companion object {
        private const val EMAIL = "hello@ezuraarc.com"
        private const val WHATSAPP = "919500264291"
        private const val WEBSITE = "https://www.ezuraarc.com"
    }

    private lateinit var vm: CellScanViewModel
    private lateinit var root: View
    private lateinit var statusPill: TextView
    private lateinit var emptyState: View
    private lateinit var servingContainer: LinearLayout
    private lateinit var locationView: TextView
    private lateinit var neighboursTitle: TextView
    private lateinit var neighboursContainer: LinearLayout
    private lateinit var statsView: TextView
    private lateinit var startStopButton: Button

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            if (vm.hasPermissions()) {
                vm.start()
            } else {
                Snackbar.make(root, R.string.permissions_denied, Snackbar.LENGTH_LONG)
                    .setAction(R.string.settings) {
                        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
                    }.show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        vm = ViewModelProvider(this)[CellScanViewModel::class.java]
        root = findViewById(android.R.id.content)
        statusPill = findViewById(R.id.statusPill)
        emptyState = findViewById(R.id.emptyState)
        servingContainer = findViewById(R.id.servingContainer)
        locationView = findViewById(R.id.locationView)
        neighboursTitle = findViewById(R.id.neighboursTitle)
        neighboursContainer = findViewById(R.id.neighboursContainer)
        statsView = findViewById(R.id.statsView)
        startStopButton = findViewById(R.id.startStopButton)

        startStopButton.setOnClickListener {
            when {
                vm.isScanning -> vm.stop()
                vm.hasPermissions() -> vm.start()
                else -> permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.READ_PHONE_STATE,
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    )
                )
            }
        }
        findViewById<Button>(R.id.saveButton).setOnClickListener { vm.export() }
        findViewById<Button>(R.id.clearButton).setOnClickListener { confirmClear() }
        findViewById<View>(R.id.logo).setOnClickListener { showAbout() }
        findViewById<View>(R.id.footer).setOnClickListener { showAbout() }

        vm.state.observe(this) { render(it) }
        vm.message.observe(this) { e -> e.take()?.let { Snackbar.make(root, it, Snackbar.LENGTH_LONG).show() } }
        vm.exported.observe(this) { e -> e.take()?.let { onExported(it) } }
    }

    override fun onStop() {
        super.onStop()
        // Android blocks cell scans from the background without extra permissions,
        // so logging pauses when the app leaves the screen (rotation is fine).
        if (!isChangingConfigurations) vm.stop()
    }

    // ---------- rendering ----------

    private fun render(s: UiState) {
        startStopButton.setText(if (s.scanning) R.string.stop else R.string.start)
        statusPill.setText(if (s.scanning) R.string.status_live else R.string.status_idle)
        statusPill.setTextColor(color(if (s.scanning) R.color.signal_4 else R.color.text_muted))
        if (s.scanning) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val hasCells = s.serving.isNotEmpty() || s.neighbours.isNotEmpty()
        emptyState.visibility = if (hasCells || s.scanning) View.GONE else View.VISIBLE

        servingContainer.removeAllViews()
        s.serving.forEach { servingContainer.addView(servingCard(it, multiSim = s.serving.size > 1)) }

        neighboursContainer.removeAllViews()
        s.neighbours.forEach { neighboursContainer.addView(neighbourRow(it, multiSim = s.serving.size > 1)) }
        val showNeighbours = s.neighbours.isNotEmpty()
        neighboursTitle.visibility = if (showNeighbours) View.VISIBLE else View.GONE
        neighboursContainer.visibility = neighboursTitle.visibility
        neighboursTitle.text = getString(R.string.nearby_cells, s.neighbours.size)

        locationView.visibility = if (hasCells) View.VISIBLE else View.GONE
        locationView.text = locationText(s)
        locationView.setTextColor(color(if (isLocationWeak(s)) R.color.signal_2 else R.color.text_muted))

        statsView.text = when {
            s.readings == 0 && s.scanning -> "Waiting for the first scan…"
            s.readings == 0 -> ""
            else -> buildString {
                append("${s.readings} readings · ${s.totalCells} cells")
                s.startedAtMs?.let { append(" · ").append(duration(System.currentTimeMillis() - it)) }
            }
        }
    }

    private fun servingCard(s: CellSummary, multiSim: Boolean): View {
        val o = s.last
        val v = LayoutInflater.from(this).inflate(R.layout.item_serving, servingContainer, false)
        val level = RadioInfo.level(o.rat, o.dbm)
        v.findViewById<TextView>(R.id.rat).text = RadioInfo.ratLabel(o.rat)
        v.findViewById<TextView>(R.id.carrier).text = listOfNotNull(
            if (multiSim || o.simSlot > 0) "SIM ${o.simSlot}" else null,
            o.carrier.ifBlank { null },
        ).joinToString(" · ")
        v.findViewById<TextView>(R.id.dbm).text = o.dbm?.let { "$it dBm" } ?: "— dBm"
        v.findViewById<TextView>(R.id.quality).apply {
            text = RadioInfo.levelName(level)
            setTextColor(levelColor(level))
        }
        v.findViewById<TextView>(R.id.band).text = o.band ?: "${RadioInfo.channelLabel(o.rat)} ${o.channel ?: "—"}"
        v.findViewById<LinearProgressIndicator>(R.id.signalBar).apply {
            setIndicatorColor(levelColor(level))
            progress = RadioInfo.percent(o.dbm)
        }
        val fields = listOf(
            "MCC-MNC" to if (o.mcc != null && o.mnc != null) "${o.mcc}-${o.mnc}" else "—",
            RadioInfo.areaLabel(o.rat) to (o.area?.toString() ?: "—"),
            "CELL ID" to (o.cellId?.toString() ?: "—"),
            (if (o.rat == "LTE") "eNB-SECTOR" else "BAND") to
                (if (o.enodeb != null) "${o.enodeb}-${o.sector}" else o.band?.substringBefore(" ·") ?: "—"),
            RadioInfo.pciLabel(o.rat) to (o.pci?.toString() ?: "—"),
            RadioInfo.channelLabel(o.rat) to (o.channel?.toString() ?: "—"),
        )
        listOf(R.id.f1, R.id.f2, R.id.f3, R.id.f4, R.id.f5, R.id.f6).zip(fields).forEach { (id, f) ->
            v.findViewById<TextView>(id).text = field(f.first, f.second)
        }
        v.setOnClickListener { copyIdentity(o) }
        return v
    }

    private fun neighbourRow(s: CellSummary, multiSim: Boolean): View {
        val o = s.last
        val v = LayoutInflater.from(this).inflate(R.layout.item_neighbour, neighboursContainer, false)
        val level = RadioInfo.level(o.rat, o.dbm)
        v.findViewById<TextView>(R.id.rat).text = when (o.rat) { "NR" -> "5G"; "LTE" -> "4G"; "WCDMA" -> "3G"; else -> "2G" }
        v.findViewById<TextView>(R.id.title).text = if (o.cellId != null) {
            "Cell ${o.cellId}"
        } else {
            "${RadioInfo.pciLabel(o.rat)} ${o.pci ?: "—"}"
        }
        v.findViewById<TextView>(R.id.subtitle).text = listOfNotNull(
            if (multiSim) "SIM ${o.simSlot}" else null,
            if (o.cellId != null) o.pci?.let { "${RadioInfo.pciLabel(o.rat)} $it" } else null,
            o.band ?: o.channel?.let { "${RadioInfo.channelLabel(o.rat)} $it" },
        ).joinToString(" · ")
        v.findViewById<TextView>(R.id.dbm).text = o.dbm?.toString() ?: "—"
        v.findViewById<LinearProgressIndicator>(R.id.signalBar).apply {
            setIndicatorColor(levelColor(level))
            progress = RadioInfo.percent(o.dbm)
        }
        return v
    }

    private fun field(label: String, value: String): CharSequence = SpannableStringBuilder().apply {
        append(label)
        setSpan(ForegroundColorSpan(color(R.color.text_muted)), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(RelativeSizeSpan(0.72f), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        append("\n").append(value)
    }

    private fun locationText(s: UiState): String {
        val l = s.location ?: return "📍 Waiting for location… (turn on Location for position tags)"
        val ageS = (System.currentTimeMillis() - l.time) / 1000
        val acc = if (l.hasAccuracy()) " · ±${l.accuracy.toInt()} m" else ""
        val src = when (l.provider) { "gps" -> "GPS"; "network" -> "network"; "fused" -> "fused"; else -> l.provider ?: "?" }
        return String.format(Locale.US, "📍 %.5f, %.5f%s · %s · %s old", l.latitude, l.longitude, acc, src, RadioInfo.age(ageS))
    }

    private fun isLocationWeak(s: UiState): Boolean {
        val l = s.location ?: return true
        return (l.hasAccuracy() && l.accuracy > 50) || System.currentTimeMillis() - l.time > 60_000
    }

    private fun duration(ms: Long): String {
        val total = ms / 1000
        return if (total >= 3600) String.format(Locale.US, "%d:%02d:%02d", total / 3600, total / 60 % 60, total % 60)
        else String.format(Locale.US, "%d:%02d", total / 60, total % 60)
    }

    private fun levelColor(level: Int) = color(
        when (level) { 4 -> R.color.signal_4; 3 -> R.color.signal_3; 2 -> R.color.signal_2; 1 -> R.color.signal_1; else -> R.color.signal_0 }
    )

    private fun color(id: Int) = ContextCompat.getColor(this, id)

    // ---------- actions ----------

    private fun copyIdentity(o: CellObservation) {
        val text = buildString {
            append("${RadioInfo.ratLabel(o.rat)} ${o.mcc ?: "?"}-${o.mnc ?: "?"} ")
            append("${RadioInfo.areaLabel(o.rat)} ${o.area ?: "?"} CID ${o.cellId ?: "?"}")
            o.enodeb?.let { append(" (eNB $it-${o.sector})") }
            o.pci?.let { append(" ${RadioInfo.pciLabel(o.rat)} $it") }
        }
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("cell", text))
        Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show()
    }

    private fun confirmClear() {
        if (!vm.hasData) return
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.clear_title)
            .setMessage(R.string.clear_body)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.clear) { _, _ -> vm.clear() }
            .show()
    }

    private fun onExported(r: ExportResult) {
        Snackbar.make(root, getString(R.string.exported, r.readings, r.sha256.take(12)), Snackbar.LENGTH_INDEFINITE)
            .setAction(R.string.share) { share(r) }
            .show()
    }

    private fun share(r: ExportResult) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, r.uri)
            putExtra(Intent.EXTRA_SUBJECT, r.name)
            putExtra(Intent.EXTRA_TEXT, "${r.name}\nSHA-256: ${r.sha256}\n\nLogged with Cell-ID Grabber by EzuraArc")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, getString(R.string.share)))
    }

    private fun showAbout() {
        MaterialAlertDialogBuilder(this)
            .setIcon(R.drawable.ic_ezuraarc_logo)
            .setTitle(R.string.about_title)
            .setMessage(R.string.about_body)
            .setPositiveButton(R.string.about_email) { _, _ ->
                open(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$EMAIL")).putExtra(Intent.EXTRA_SUBJECT, getString(R.string.email_subject)))
            }
            .setNeutralButton(R.string.about_website) { _, _ -> open(Intent(Intent.ACTION_VIEW, Uri.parse(WEBSITE))) }
            .setNegativeButton(R.string.about_whatsapp) { _, _ ->
                open(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$WHATSAPP?text=" + Uri.encode("Hi EzuraArc, I found you through Cell-ID Grabber."))))
            }
            .show()
    }

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Snackbar.make(root, "No app found to open this.", Snackbar.LENGTH_SHORT).show()
        }
    }
}
