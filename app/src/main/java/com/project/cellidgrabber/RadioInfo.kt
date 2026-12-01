package com.project.cellidgrabber

/** Human-friendly labels for channels and signal levels. Pure Kotlin, unit tested. */
object RadioInfo {

    private data class Band(val name: String, val mhz: String, val range: LongRange)

    // Downlink channel ranges for the bands in use in India (3GPP 36.101 / 38.104 / 25.101 / 45.005).
    private val LTE = listOf(
        Band("B1", "2100", 0L..599), Band("B3", "1800", 1200L..1949), Band("B7", "2600", 2750L..3449),
        Band("B5", "850", 2400L..2649), Band("B8", "900", 3450L..3799), Band("B20", "800", 6150L..6449),
        Band("B28", "700", 9210L..9659), Band("B40", "2300", 38650L..39649), Band("B41", "2500", 39650L..41589),
    )
    private val NR = listOf(
        Band("n28", "700", 151600L..160600), Band("n5", "850", 173800L..178800), Band("n8", "900", 185000L..192000),
        Band("n3", "1800", 361000L..376000), Band("n1", "2100", 422000L..434000), Band("n40", "2300", 460000L..480000),
        Band("n41", "2500", 499200L..537999), Band("n78", "3500", 620000L..653333),
        Band("n258", "26000", 2016667L..2070832),
    )
    private val WCDMA = listOf(Band("B1", "2100", 10562L..10838), Band("B8", "900", 2937L..3088))
    private val GSM = listOf(
        Band("GSM", "900", 1L..124), Band("DCS", "1800", 512L..885), Band("E-GSM", "900", 975L..1023),
    )

    /** e.g. "B3 · 1800 MHz", "n78 · 3500 MHz", or null if unknown. */
    fun band(rat: String, channel: Int?): String? {
        val ch = channel?.toLong() ?: return null
        val table = when (rat) {
            "LTE" -> LTE; "NR" -> NR; "WCDMA" -> WCDMA; "GSM" -> GSM; else -> return null
        }
        return table.firstOrNull { ch in it.range }?.let { "${it.name} · ${it.mhz} MHz" }
    }

    fun channelLabel(rat: String) = when (rat) {
        "LTE" -> "EARFCN"; "NR" -> "NR-ARFCN"; "WCDMA" -> "UARFCN"; else -> "ARFCN"
    }

    fun areaLabel(rat: String) = if (rat == "LTE" || rat == "NR") "TAC" else "LAC"

    fun pciLabel(rat: String) = when (rat) {
        "WCDMA" -> "PSC"; "GSM" -> "BSIC"; else -> "PCI"
    }

    fun ratLabel(rat: String) = when (rat) {
        "NR" -> "5G NR"; "LTE" -> "4G LTE"; "WCDMA" -> "3G"; "GSM" -> "2G"; else -> rat
    }

    /** Signal level 0 (very weak) .. 4 (excellent). LTE/NR use RSRP; 2G/3G use RSSI/RSCP. */
    fun level(rat: String, dbm: Int?): Int {
        val d = dbm ?: return 0
        val t = if (rat == "LTE" || rat == "NR") intArrayOf(-80, -90, -100, -110) else intArrayOf(-70, -85, -95, -105)
        return when {
            d >= t[0] -> 4
            d >= t[1] -> 3
            d >= t[2] -> 2
            d >= t[3] -> 1
            else -> 0
        }
    }

    fun levelName(level: Int) = when (level) {
        4 -> "Excellent"; 3 -> "Good"; 2 -> "Fair"; 1 -> "Weak"; else -> "Very weak"
    }

    /** 0..100 for a progress bar. */
    fun percent(dbm: Int?): Int {
        val d = dbm ?: return 0
        return (((d + 130) * 100) / 70).coerceIn(0, 100)
    }

    /** "12 s", "3 min", "2 h". */
    fun age(seconds: Long?): String? {
        val s = seconds ?: return null
        return when {
            s < 60 -> "$s s"
            s < 3600 -> "${s / 60} min"
            else -> "${s / 3600} h"
        }
    }
}
