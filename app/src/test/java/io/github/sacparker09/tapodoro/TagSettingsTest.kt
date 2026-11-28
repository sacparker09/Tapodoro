package io.github.sacparker09.tapodoro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TagSettingsTest {

    @Test
    fun legacyTagHasNoSettings() {
        assertTrue(TagSettings.decode("work").isEmpty)
        assertTrue(TagSettings.decode("").isEmpty)
    }

    @Test
    fun roundTripsAllFields() {
        val tag = TagSettings(focusMinutes = 50, shortBreak = 10, longBreak = 20, longBreakEvery = 3, label = "Home work; 2=b")
        assertEquals(tag, TagSettings.decode(tag.encode()))
    }

    @Test
    fun emptySettingsEncodeToVersionOnly() {
        assertEquals("v1", TagSettings().encode())
        assertTrue(TagSettings.decode("v1").isEmpty)
    }

    @Test
    fun partialSettingsKeepOtherFieldsNull() {
        val tag = TagSettings.decode("v1;f=45")
        assertEquals(TagSettings(focusMinutes = 45), tag)
    }

    @Test
    fun ignoresOutOfRangeAndGarbageValues() {
        val tag = TagSettings.decode("v1;f=0;s=999;l=abc;e=1;zz=5;broken;n=")
        assertTrue(tag.isEmpty)
    }

    @Test
    fun ignoresUnknownVersions() {
        assertTrue(TagSettings.decode("v2;f=25").isEmpty)
    }

    @Test
    fun labelIsTrimmedAndCapped() {
        val tag = TagSettings.decode(TagSettings(label = "  A   very long label that keeps going  ").encode())
        assertEquals("A very long label th", tag.label)
    }

    @Test
    fun fitsOnTheSmallestTag() {
        // NTAG213 holds 137 bytes of NDEF; the MIME type and app record take about 80
        val full = TagSettings(180, 120, 120, 10, "W".repeat(20)).encode()
        assertTrue("payload is ${full.length} bytes", full.toByteArray().size <= 50)
    }
}
