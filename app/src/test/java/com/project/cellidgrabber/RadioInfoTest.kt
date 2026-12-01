package com.project.cellidgrabber

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RadioInfoTest {

    @Test
    fun bandsSeenInRealJioLog() {
        // Values from a field test on a Jio SIM in Tamil Nadu (Dec 2026).
        assertEquals("B3 · 1800 MHz", RadioInfo.band("LTE", 1465))
        assertEquals("B5 · 850 MHz", RadioInfo.band("LTE", 2520))
        assertEquals("n78 · 3500 MHz", RadioInfo.band("NR", 634080))
    }

    @Test
    fun otherIndianBands() {
        assertEquals("B40 · 2300 MHz", RadioInfo.band("LTE", 39150))
        assertEquals("n28 · 700 MHz", RadioInfo.band("NR", 152690))
        assertEquals("DCS · 1800 MHz", RadioInfo.band("GSM", 600))
        assertNull(RadioInfo.band("LTE", null))
        assertNull(RadioInfo.band("LTE", 99999))
    }

    @Test
    fun signalLevels() {
        assertEquals(4, RadioInfo.level("LTE", -75))
        assertEquals(2, RadioInfo.level("NR", -100))
        assertEquals(1, RadioInfo.level("LTE", -108))
        assertEquals(0, RadioInfo.level("LTE", -125))
        assertEquals(3, RadioInfo.level("GSM", -80))
        assertEquals(0, RadioInfo.level("LTE", null))
    }

    @Test
    fun percentIsClamped() {
        assertEquals(0, RadioInfo.percent(-140))
        assertEquals(100, RadioInfo.percent(-50))
        assertEquals(50, RadioInfo.percent(-95))
    }

    @Test
    fun ageLabels() {
        assertEquals("42 s", RadioInfo.age(42))
        assertEquals("3 min", RadioInfo.age(200))
        assertEquals("2 h", RadioInfo.age(7300))
    }
}
