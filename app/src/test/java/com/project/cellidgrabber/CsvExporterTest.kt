package com.project.cellidgrabber

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class CsvExporterTest {

    private fun obs(
        rat: String = "LTE",
        mnc: String? = "05",
        cellId: Long? = 30_123_457L,
        carrier: String = "Jio",
        serving: Boolean = true,
    ) = CellObservation(
        timestampMs = 1_764_576_000_000L, simSlot = 1, carrier = carrier, rat = rat, serving = serving,
        mcc = "405", mnc = mnc, area = 1234, cellId = cellId, pci = 101, channel = 1850, dbm = -95,
        lat = 11.2189, lon = 78.1674, accuracyM = 8f,
    )

    @Test
    fun mncKeepsLeadingZero() {
        val csv = CsvExporter.toCsv(listOf(obs(mnc = "05")), emptyMap(), ZoneId.of("Asia/Kolkata"))
        assertTrue(csv.lines()[1].contains(",405,05,"))
    }

    @Test
    fun lteEcIsSplitIntoEnodebAndSector() {
        val o = obs(cellId = 30_123_457L) // 117_669 * 256 + 193
        assertEquals(117_669L, o.enodeb)
        assertEquals(193L, o.sector)
        assertNull(obs(rat = "NR").enodeb)
    }

    @Test
    fun timestampIsIsoWithOffset() {
        val csv = CsvExporter.toCsv(listOf(obs()), emptyMap(), ZoneId.of("Asia/Kolkata"))
        assertTrue(csv.lines()[1].startsWith("2025-12-01T13:30:00+05:30,1764576000000,"))
    }

    @Test
    fun metaHeaderAndColumnsComeFirst() {
        val csv = CsvExporter.toCsv(emptyList(), linkedMapOf("app" to "x"))
        val lines = csv.lines()
        assertEquals("# app: x", lines[0])
        assertEquals(CsvExporter.COLUMNS.joinToString(","), lines[1])
    }

    @Test
    fun fieldsWithCommasAreQuoted() {
        assertEquals("\"Airtel, IN\"", CsvExporter.escape("Airtel, IN"))
        assertEquals("\"say \"\"hi\"\"\"", CsvExporter.escape("say \"hi\""))
        assertEquals("", CsvExporter.escape(null))
    }

    @Test
    fun sha256MatchesKnownVector() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            CsvExporter.sha256Hex("abc".toByteArray()),
        )
    }

    @Test
    fun summaryTracksBestSignalAndServing() {
        val s = CellSummary.from(obs(serving = false)).update(obs().copy(dbm = -80, serving = true))
        assertEquals(2, s.samples)
        assertEquals(-80, s.bestDbm)
        assertTrue(s.everServing)
    }
}
