package com.project.cellidgrabber

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.ContentValues
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.telephony.CellInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.MutableLiveData
import java.time.Instant
import kotlin.concurrent.thread

/** One-shot event for LiveData (snackbars, share sheets). */
class Event<T>(private val value: T) {
    private var handled = false
    fun take(): T? = if (handled) null else value.also { handled = true }
}

data class ExportResult(val uri: Uri, val name: String, val sha256: String, val readings: Int)

data class UiState(
    val scanning: Boolean = false,
    val serving: List<CellSummary> = emptyList(),
    val neighbours: List<CellSummary> = emptyList(),
    val totalCells: Int = 0,
    val readings: Int = 0,
    val startedAtMs: Long? = null,
    val location: Location? = null,
)

/**
 * Owns the scan loop so it survives rotation. Polls every SIM with requestCellInfoUpdate
 * (fresh modem data, nothing to leak) and tags every reading with time and location.
 */
class CellScanViewModel(app: Application) : AndroidViewModel(app) {

    companion object {
        const val POLL_INTERVAL_MS = 5_000L
        private const val MAX_OBSERVATIONS = 50_000
        private const val EXPORT_DIR = "CellIdGrabber"
    }

    private val tm = app.getSystemService(TelephonyManager::class.java)
    private val sm = app.getSystemService(SubscriptionManager::class.java)
    private val lm = app.getSystemService(LocationManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val mainExecutor = ContextCompat.getMainExecutor(app)

    private val observations = ArrayDeque<CellObservation>()
    private val summaries = LinkedHashMap<String, CellSummary>()
    private var lastLocation: Location? = null
    private var startedAtMs: Long? = null

    val state = MutableLiveData(UiState())
    val message = MutableLiveData<Event<String>>()
    val exported = MutableLiveData<Event<ExportResult>>()

    // All four overridden on purpose: on Android 10 the last three are abstract and a lambda crashes.
    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            val prev = lastLocation
            // Take clearly newer fixes; among fixes of about the same age, keep the more accurate one.
            val newer = prev == null || location.time > prev.time + 10_000
            val sameAgeBetter = prev != null && location.time >= prev.time - 10_000 && location.accuracy <= prev.accuracy
            if (newer || sameAgeBetter) {
                lastLocation = location
            }
        }
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }

    private val tick = object : Runnable {
        override fun run() {
            pollOnce()
            handler.postDelayed(this, POLL_INTERVAL_MS)
        }
    }

    val isScanning get() = state.value?.scanning == true
    val hasData get() = observations.isNotEmpty()

    fun hasPermissions(): Boolean {
        val ctx = getApplication<Application>()
        return listOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.ACCESS_FINE_LOCATION).all {
            ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun start() {
        if (isScanning || !hasPermissions()) return
        if (startedAtMs == null) startedAtMs = System.currentTimeMillis()
        publish(scanning = true)
        startLocation()
        handler.post(tick)
    }

    fun stop() {
        handler.removeCallbacks(tick)
        lm.removeUpdates(locationListener)
        if (isScanning) publish(scanning = false)
    }

    fun clear() {
        observations.clear()
        summaries.clear()
        startedAtMs = if (isScanning) System.currentTimeMillis() else null
        publish(scanning = isScanning)
    }

    @SuppressLint("MissingPermission")
    private fun startLocation() {
        val providers = buildList {
            add(LocationManager.GPS_PROVIDER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }
        var anyEnabled = false
        for (provider in providers) {
            try {
                if (!lm.isProviderEnabled(provider)) continue
                anyEnabled = true
                lm.getLastKnownLocation(provider)?.let { locationListener.onLocationChanged(it) }
                lm.requestLocationUpdates(provider, 2_000L, 0f, locationListener, Looper.getMainLooper())
            } catch (e: SecurityException) {
                message.value = Event("Location permission missing. Readings will have no position.")
            } catch (e: IllegalArgumentException) {
                // provider not present on this device
            }
        }
        if (!anyEnabled) message.value = Event("Location is off. Turn it on to tag readings with position.")
    }

    @SuppressLint("MissingPermission")
    private fun pollOnce() {
        val subs = try { sm.activeSubscriptionInfoList.orEmpty() } catch (e: SecurityException) { emptyList() }
        val targets = if (subs.isEmpty()) {
            listOf(Triple(tm, 0, tm.networkOperatorName.orEmpty()))
        } else {
            subs.map { Triple(tm.createForSubscriptionId(it.subscriptionId), it.simSlotIndex + 1, carrierName(it.carrierName, it.displayName)) }
        }
        for ((t, slot, carrier) in targets) {
            try {
                t.requestCellInfoUpdate(mainExecutor, object : TelephonyManager.CellInfoCallback() {
                    override fun onCellInfo(cellInfo: List<CellInfo>) = ingest(cellInfo, slot, carrier)
                    override fun onError(errorCode: Int, detail: Throwable?) {
                        // Modem refused a fresh scan; fall back to the cached list.
                        val cached = try { t.allCellInfo.orEmpty() } catch (e: SecurityException) { emptyList() }
                        ingest(cached, slot, carrier)
                    }
                })
            } catch (e: SecurityException) {
                stop()
                message.value = Event("Permission was revoked. Tap Start to grant it again.")
            }
        }
    }

    private fun carrierName(carrier: CharSequence?, display: CharSequence?): String {
        val c = carrier?.toString()?.trim().orEmpty()
        val d = display?.toString()?.trim().orEmpty()
        return c.ifEmpty { d }
    }

    private fun ingest(list: List<CellInfo>, slot: Int, carrier: String) {
        if (!isScanning) return
        val now = System.currentTimeMillis()
        val loc = lastLocation
        for (info in list) {
            val o = CellParser.parse(info, slot, carrier, loc, now) ?: continue
            if (observations.size >= MAX_OBSERVATIONS) observations.removeFirst()
            observations.addLast(o)
            summaries[o.key] = summaries[o.key]?.update(o) ?: CellSummary.from(o)
        }
        publish(scanning = true)
    }

    private fun publish(scanning: Boolean) {
        val now = System.currentTimeMillis()
        val fresh = now - 3 * POLL_INTERVAL_MS
        // Live view shows only what was seen in the last few polls; history stays in the CSV.
        val live = summaries.values.filter { !scanning || it.last.timestampMs >= fresh }
        val serving = live.filter { it.last.serving }
            .groupBy { it.last.simSlot }.map { (_, cells) -> cells.maxBy { it.last.timestampMs } }
            .sortedBy { it.last.simSlot }
        val neighbours = (live - serving.toSet()).sortedByDescending { it.last.dbm ?: Int.MIN_VALUE }
        state.value = UiState(
            scanning = scanning,
            serving = serving,
            neighbours = neighbours,
            totalCells = summaries.size,
            readings = observations.size,
            startedAtMs = startedAtMs,
            location = lastLocation,
        )
    }

    /** Writes the full timestamped log as CSV to Documents/CellIdGrabber, plus a .sha256 file. */
    fun export() {
        if (observations.isEmpty()) {
            message.value = Event("Nothing to export yet. Tap Start first.")
            return
        }
        val snapshot = observations.toList()
        val ctx = getApplication<Application>()
        thread(name = "csv-export") {
            try {
                val version = try {
                    ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
                } catch (e: Exception) { "?" }
                val meta = linkedMapOf(
                    "app" to "Cell-ID Grabber $version by EzuraArc (ezuraarc.com)",
                    "exported_at" to Instant.now().toString(),
                    "device" to "${Build.MANUFACTURER} ${Build.MODEL}",
                    "android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                    "readings" to snapshot.size.toString(),
                )
                val bytes = CsvExporter.toCsv(snapshot, meta).toByteArray(Charsets.UTF_8)
                val hash = CsvExporter.sha256Hex(bytes)
                val name = "cells_${System.currentTimeMillis()}.csv"
                val uri = write(name, "text/csv", bytes)
                write("$name.sha256", "text/plain", "$hash  $name\n".toByteArray(Charsets.UTF_8))
                exported.postValue(Event(ExportResult(uri, name, hash, snapshot.size)))
            } catch (e: Exception) {
                message.postValue(Event("Export failed: ${e.message}"))
            }
        }
    }

    private fun write(name: String, mime: String, bytes: ByteArray): Uri {
        val resolver = getApplication<Application>().contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOCUMENTS}/$EXPORT_DIR")
        }
        val uri = resolver.insert(MediaStore.Files.getContentUri("external"), values)
            ?: error("could not create $name")
        resolver.openOutputStream(uri).use { out ->
            requireNotNull(out) { "could not open $name" }.write(bytes)
        }
        return uri
    }

    override fun onCleared() {
        stop()
    }
}
