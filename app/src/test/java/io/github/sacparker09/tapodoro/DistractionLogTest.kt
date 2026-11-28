package io.github.sacparker09.tapodoro

import org.junit.Assert.assertEquals
import org.junit.Test

class DistractionLogTest {

    @Test
    fun roundTrips() {
        val counts = mapOf("com.google.android.youtube" to 2, "com.android.chrome" to 1)
        assertEquals(counts, DistractionLog.decode(DistractionLog.encode(counts)))
    }

    @Test
    fun emptyOrMissingIsEmpty() {
        assertEquals(emptyMap<String, Int>(), DistractionLog.decode(null))
        assertEquals(emptyMap<String, Int>(), DistractionLog.decode(""))
    }

    @Test
    fun skipsBadLines() {
        val text = "com.a=2\ngarbage\n=3\ncom.b=x\ncom.c=0\ncom.d=-1\ncom.e=1"
        assertEquals(mapOf("com.a" to 2, "com.e" to 1), DistractionLog.decode(text))
    }

    @Test
    fun sortsMostFirstThenByName() {
        val sorted = DistractionLog.sorted(mapOf("b" to 1, "a" to 1, "c" to 5))
        assertEquals(listOf("c" to 5, "a" to 1, "b" to 1), sorted)
    }
}
