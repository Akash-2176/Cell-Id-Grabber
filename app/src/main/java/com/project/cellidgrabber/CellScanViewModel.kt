package com.project.cellidgrabber

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.ContentValues
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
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

/**
 * Owns the scan loop so it survives screen rotation.
 * Polls every SIM with requestCellInfoUpdate (fresh modem data, no listeners to leak)
 * and tags every reading with time + GPS.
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

    val cells = MutableLiveData<List<CellSummary>>(emptyList())
    val status = MutableLiveData("Tap Start to begin logging.")
    val scanning = MutableLiveData(false)

    // All four methods overridden on purpose: on Android 10 the last three are still abstract,
    // and a lambda here crashes with AbstractMethodError.
    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            val prev = lastLocation
            if (prev == null || location.time >= prev.time) lastLocation = location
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

    fun hasPermissions(): Boolean {
        val ctx = getApplication<Application>()
        return listOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.ACCESS_FINE_LOCATION).all {
            ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun start() {
        if (scanning.value == true) return
        if (!hasPermissions()) {
            status.value = "Phone and precise location permissions are required."
            return
        }
        scanning.value = true
        status.value = "Logging… keep the app open."
        startLocation()
        handler.post(tick)
    }

    fun stop() {
        handler.removeCallbacks(tick)
        lm.removeUpdates(locationListener)
        if (scanning.value == true) {
            scanning.value = false
            status.value = "Stopped. ${observations.size} readings, ${summaries.size} cells."
        }
    }

    fun clear() {
        observations.clear()
        summaries.clear()
        cells.value = emptyList()
        status.value = if (scanning.value == true) "Cleared. Still logging…" else "Cleared."
    }

    @SuppressLint("MissingPermission")
    private fun startLocation() {
        for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            try {
                if (!lm.isProviderEnabled(provider)) continue
                lm.getLastKnownLocation(provider)?.let { locationListener.onLocationChanged(it) }
                lm.requestLocationUpdates(provider, 2_000L, 0f, locationListener, Looper.getMainLooper())
            } catch (e: SecurityException) {
                status.value = "Location permission missing — readings will have no GPS."
            } catch (e: IllegalArgumentException) {
                // provider not present on this device
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun pollOnce() {
        val subs = try { sm.activeSubscriptionInfoList.orEmpty() } catch (e: SecurityException) { emptyList() }
        val targets = if (subs.isEmpty()) {
            listOf(Triple(tm, 0, tm.networkOperatorName.orEmpty()))
        } else {
            subs.map { Triple(tm.createForSubscriptionId(it.subscriptionId), it.simSlotIndex + 1, it.carrierName?.toString().orEmpty()) }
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
                status.value = "Permission revoked — stop and grant permissions again."
            }
        }
    }

    private fun ingest(list: List<CellInfo>, slot: Int, carrier: String) {
        if (scanning.value != true) return
        val now = System.currentTimeMillis()
        val loc = lastLocation
        for (info in list) {
            val o = CellParser.parse(info, slot, carrier, loc, now) ?: continue
            if (observations.size >= MAX_OBSERVATIONS) observations.removeFirst()
            observations.addLast(o)
            summaries[o.key] = summaries[o.key]?.update(o) ?: CellSummary.from(o)
        }
        val fresh = now - 3 * POLL_INTERVAL_MS
        cells.value = summaries.values.sortedWith(
            compareByDescending<CellSummary> { it.last.serving && it.last.timestampMs >= fresh }
                .thenByDescending { it.last.timestampMs }
        )
        val gps = if (loc != null) "GPS ±${loc.accuracy.toInt()} m" else "waiting for GPS"
        status.value = "Logging… ${summaries.size} cells, ${observations.size} readings, $gps"
    }

    /** Writes the full timestamped log as CSV to Documents/CellIdGrabber, plus a .sha256 file. */
    fun export() {
        if (observations.isEmpty()) {
            status.value = "Nothing to export yet."
            return
        }
        val snapshot = observations.toList()
        val ctx = getApplication<Application>()
        status.value = "Exporting ${snapshot.size} readings…"
        thread(name = "csv-export") {
            val message = try {
                val version = try {
                    ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
                } catch (e: Exception) { "?" }
                val meta = linkedMapOf(
                    "app" to "Cell-ID Grabber $version",
                    "exported_at" to Instant.now().toString(),
                    "device" to "${Build.MANUFACTURER} ${Build.MODEL}",
                    "android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                    "readings" to snapshot.size.toString(),
                )
                val bytes = CsvExporter.toCsv(snapshot, meta).toByteArray(Charsets.UTF_8)
                val hash = CsvExporter.sha256Hex(bytes)
                val name = "cells_${System.currentTimeMillis()}.csv"
                write(name, "text/csv", bytes)
                write("$name.sha256", "text/plain", "$hash  $name\n".toByteArray(Charsets.UTF_8))
                "Saved Documents/$EXPORT_DIR/$name\nSHA-256: $hash"
            } catch (e: Exception) {
                "Export failed: ${e.message}"
            }
            status.postValue(message)
        }
    }

    private fun write(name: String, mime: String, bytes: ByteArray) {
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
    }

    override fun onCleared() {
        stop()
    }
}
