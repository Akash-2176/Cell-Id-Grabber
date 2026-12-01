package com.project.cellidgrabber

import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Builds the evidence log (CSV) and its SHA-256. No Android dependencies. */
object CsvExporter {

    val COLUMNS = listOf(
        "timestamp_iso", "timestamp_ms", "sim_slot", "carrier", "rat", "serving",
        "mcc", "mnc", "lac_tac", "cell_id", "enodeb_id", "sector", "pci_psc_bsic",
        "arfcn", "band", "dbm", "lat", "lon", "location_accuracy_m", "location_provider", "location_age_s",
    )

    private val ISO = DateTimeFormatter.ISO_OFFSET_DATE_TIME

    fun toCsv(
        observations: List<CellObservation>,
        meta: Map<String, String>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String = buildString {
        meta.forEach { (k, v) -> append("# ").append(k).append(": ").append(v.replace('\n', ' ')).append('\n') }
        append(COLUMNS.joinToString(",")).append('\n')
        for (o in observations) {
            val row = listOf(
                ISO.format(Instant.ofEpochMilli(o.timestampMs).atZone(zone)),
                o.timestampMs, o.simSlot, o.carrier, o.rat, o.serving,
                o.mcc, o.mnc, o.area, o.cellId, o.enodeb, o.sector, o.pci,
                o.channel, o.band, o.dbm, o.lat, o.lon, o.accuracyM, o.locationProvider, o.locationAgeS,
            )
            append(row.joinToString(",") { escape(it) }).append('\n')
        }
    }

    fun escape(value: Any?): String {
        val s = value?.toString() ?: return ""
        return if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + s.replace("\"", "\"\"") + "\""
        } else s
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
