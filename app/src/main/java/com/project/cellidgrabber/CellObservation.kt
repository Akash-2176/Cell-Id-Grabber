package com.project.cellidgrabber

/**
 * One reading of one cell at one moment. Plain Kotlin so it can be unit tested on the JVM.
 *
 * MCC/MNC are kept as strings on purpose: "05" and "005" are different MNCs and must
 * match operator CDR / tower-dump records exactly.
 */
data class CellObservation(
    val timestampMs: Long,
    val simSlot: Int,          // 1-based; 0 = unknown / single SIM
    val carrier: String,
    val rat: String,           // GSM, WCDMA, LTE, NR
    val serving: Boolean,      // true = the cell the phone is registered on
    val mcc: String?,
    val mnc: String?,
    val area: Int?,            // LAC (GSM/WCDMA) or TAC (LTE/NR)
    val cellId: Long?,         // CID / ECI (28-bit) / NCI (36-bit)
    val pci: Int?,             // BSIC / PSC / PCI
    val channel: Int?,         // ARFCN / UARFCN / EARFCN / NR-ARFCN
    val dbm: Int?,
    val lat: Double?,
    val lon: Double?,
    val accuracyM: Float?,
    val locationProvider: String? = null,  // gps / network / fused
    val locationAgeS: Long? = null,        // how old the fix was when this reading was taken
) {
    /** Identity of the physical cell as seen from one SIM. Neighbours without a CID fall back to PCI + channel. */
    val key: String
        get() = listOf(simSlot, rat, mcc, mnc, area, cellId ?: "pci$pci@$channel").joinToString("|")

    /** LTE only: eNodeB ID and sector, derived from the 28-bit ECI (ECI = eNB * 256 + sector). */
    val enodeb: Long? get() = if (rat == "LTE") cellId?.let { it shr 8 } else null
    val sector: Long? get() = if (rat == "LTE") cellId?.let { it and 0xFF } else null

    val band: String? get() = RadioInfo.band(rat, channel)
}

/** Rolled-up view of one cell for the on-screen table. */
data class CellSummary(
    val firstSeenMs: Long,
    val last: CellObservation,
    val samples: Int,
    val bestDbm: Int?,
    val everServing: Boolean,
) {
    fun update(o: CellObservation) = copy(
        last = o,
        samples = samples + 1,
        bestDbm = listOfNotNull(bestDbm, o.dbm).maxOrNull(),
        everServing = everServing || o.serving,
    )

    companion object {
        fun from(o: CellObservation) = CellSummary(o.timestampMs, o, 1, o.dbm, o.serving)
    }
}
