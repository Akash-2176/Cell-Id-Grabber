package com.project.cellidgrabber

import android.location.Location
import android.telephony.CellIdentityNr
import android.telephony.CellInfo
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma

/** Turns Android's CellInfo objects into [CellObservation]s. Handles 2G, 3G, 4G and 5G NR. */
object CellParser {

    // Values some modems still report instead of CellInfo.UNAVAILABLE.
    private const val LEGACY_28BIT_INVALID = 0x0FFFFFFFL
    private val INVALID_AREA = setOf(0, 0xFFFE, 0xFFFF)

    private fun Int.valid(): Int? = takeIf { it != CellInfo.UNAVAILABLE && it != Int.MAX_VALUE }
    private fun Long.valid(): Long? = takeIf { it != CellInfo.UNAVAILABLE_LONG && it != Long.MAX_VALUE }
    private fun Int.validArea(): Int? = valid()?.takeIf { it !in INVALID_AREA }
    private fun String?.validCode(): String? = this?.takeIf { it.isNotBlank() }

    fun parse(info: CellInfo, simSlot: Int, carrier: String, loc: Location?, now: Long): CellObservation? {
        val o = when (info) {
            is CellInfoLte -> info.cellIdentity.let { id ->
                obs(now, simSlot, carrier, "LTE", info.isRegistered, id.mccString, id.mncString,
                    id.tac.validArea(), id.ci.valid()?.toLong()?.takeIf { it != LEGACY_28BIT_INVALID },
                    id.pci.valid(), id.earfcn.valid(), info.cellSignalStrength.dbm.valid(), loc)
            }
            is CellInfoNr -> (info.cellIdentity as CellIdentityNr).let { id ->
                obs(now, simSlot, carrier, "NR", info.isRegistered, id.mccString, id.mncString,
                    id.tac.validArea(), id.nci.valid()?.takeIf { it != LEGACY_28BIT_INVALID },
                    id.pci.valid(), id.nrarfcn.valid(), info.cellSignalStrength.dbm.valid(), loc)
            }
            is CellInfoWcdma -> info.cellIdentity.let { id ->
                obs(now, simSlot, carrier, "WCDMA", info.isRegistered, id.mccString, id.mncString,
                    id.lac.validArea(), id.cid.valid()?.toLong()?.takeIf { it != LEGACY_28BIT_INVALID },
                    id.psc.valid(), id.uarfcn.valid(), info.cellSignalStrength.dbm.valid(), loc)
            }
            is CellInfoGsm -> info.cellIdentity.let { id ->
                obs(now, simSlot, carrier, "GSM", info.isRegistered, id.mccString, id.mncString,
                    id.lac.validArea(), id.cid.valid()?.takeIf { it != 0xFFFF }?.toLong(),
                    id.bsic.valid(), id.arfcn.valid(), info.cellSignalStrength.dbm.valid(), loc)
            }
            else -> return null
        }
        // A neighbour with no identity at all is useless for matching records.
        return o.takeIf { it.cellId != null || it.pci != null }
    }

    private fun obs(
        now: Long, slot: Int, carrier: String, rat: String, serving: Boolean,
        mcc: String?, mnc: String?, area: Int?, cellId: Long?, pci: Int?, channel: Int?,
        dbm: Int?, loc: Location?,
    ) = CellObservation(
        timestampMs = now, simSlot = slot, carrier = carrier, rat = rat, serving = serving,
        mcc = mcc.validCode(), mnc = mnc.validCode(), area = area, cellId = cellId,
        pci = pci, channel = channel, dbm = dbm,
        lat = loc?.latitude, lon = loc?.longitude, accuracyM = loc?.takeIf { it.hasAccuracy() }?.accuracy,
        locationProvider = loc?.provider,
        locationAgeS = loc?.let { ((now - it.time) / 1000).coerceAtLeast(0) },
    )
}
