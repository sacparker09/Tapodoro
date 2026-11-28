package io.github.sacparker09.tapodoro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HouseholdCodeTest {

    private val key = "0123456789abcdef0123456789abcdef"

    @Test
    fun plainCodeRoundTrips() {
        val code = HouseholdCode(key)
        assertEquals("TAPODORO:$key", code.encode())
        assertEquals(code, HouseholdCode.parse(code.encode()))
    }

    @Test
    fun settingsRoundTrip() {
        val code = HouseholdCode(key, TagSettings(focusMinutes = 45, shortBreak = 10, label = "Homework"))
        assertEquals(code, HouseholdCode.parse(code.encode()))
    }

    @Test
    fun oldPerInstallCodeStillReads() {
        val code = HouseholdCode.parse("TAPBLOK:$key")
        assertEquals(key, code?.key)
        assertTrue(code!!.settings.isEmpty)
    }

    @Test
    fun rejectsOtherText() {
        assertNull(HouseholdCode.parse(null))
        assertNull(HouseholdCode.parse("TAPBLOK_TOGGLE"))
        assertNull(HouseholdCode.parse("https://example.com"))
        assertNull(HouseholdCode.parse("TAPODORO:short"))
        assertNull(HouseholdCode.parse("TAPODORO:${key.uppercase()}"))
    }

    @Test
    fun badSettingsFallBackToNone() {
        val code = HouseholdCode.parse("TAPODORO:$key?garbage")
        assertEquals(key, code?.key)
        assertTrue(code!!.settings.isEmpty)
    }
}
