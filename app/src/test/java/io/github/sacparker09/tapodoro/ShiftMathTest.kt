package io.github.sacparker09.tapodoro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShiftMathTest {

    private val rest = WorkShift.Kind.REST
    private val meal = WorkShift.Kind.MEAL
    private val california = WorkShift.Preset.CALIFORNIA.rules!!

    /**
     * Runs a whole shift of back-to-back rounds under [rules] and returns
     * (minute the break started, kind, length) for every rest and main break it arranged.
     */
    private fun simulate(
        rules: ShiftRules, round: Int, normalBreak: Int, shiftMinutes: Int
    ): List<Triple<Int, WorkShift.Kind, Int>> {
        val out = mutableListOf<Triple<Int, WorkShift.Kind, Int>>()
        var t = 0
        var rests = 0
        var meals = 0
        while (true) {
            t += round // the round
            if (t >= shiftMinutes) break
            val kind = ShiftMath.dueAfterRound(rules, t, rests, meals, round, normalBreak)
            val length = kind?.let { maxOf(normalBreak, rules.minutesOf(it, meals)) } ?: normalBreak
            if (kind == meal) meals++ else if (kind == rest) rests++
            if (kind != null) out += Triple(t, kind, length)
            t += length
        }
        return out
    }

    @Test
    fun californiaEightHourDayWith25MinuteRounds() {
        val breaks = simulate(california, round = 25, normalBreak = 5, shiftMinutes = 8 * 60)
        assertEquals(listOf(rest, meal, rest), breaks.map { it.second })
        val (firstRest, mealAt, secondRest) = breaks.map { it.first }
        assertTrue("first rest near 2 h, was $firstRest", firstRest in 105..135)
        assertTrue("meal near hour 4 (an hour before its hour-5 deadline), was $mealAt", mealAt in 225..255)
        assertTrue("second rest near 6 h, was $secondRest", secondRest in 345..375)
        assertEquals(listOf(10, 30, 10), breaks.map { it.third })
    }

    @Test
    fun californiaEightHourDayWithHourLongRounds() {
        val breaks = simulate(california, round = 60, normalBreak = 10, shiftMinutes = 8 * 60)
        assertEquals(listOf(rest, meal, rest), breaks.map { it.second })
        val mealAt = breaks.first { it.second == meal }.first
        assertTrue("meal starts by the end of hour 5, was $mealAt", mealAt <= 300)
        // Each rest falls inside its own 4-hour stretch
        val rests = breaks.filter { it.second == rest }.map { it.first }
        assertTrue(rests[0] < 240 && rests[1] in 240 until 480)
    }

    @Test
    fun californiaTwelveHourDayGetsTwoMealsAndThreeRests() {
        val breaks = simulate(california, round = 25, normalBreak = 5, shiftMinutes = 12 * 60)
        assertEquals(2, breaks.count { it.second == meal })
        assertEquals(3, breaks.count { it.second == rest })
        val secondMeal = breaks.filter { it.second == meal }[1].first
        assertTrue("second meal by the end of hour 10, was $secondMeal", secondMeal <= 600)
    }

    @Test
    fun californiaShortShiftHasNoMeal() {
        val breaks = simulate(california, round = 25, normalBreak = 5, shiftMinutes = 4 * 60)
        assertEquals(listOf(rest), breaks.map { it.second })
    }

    @Test
    fun ukGetsOneTwentyMinuteBreakBeforeSixHours() {
        val breaks = simulate(WorkShift.Preset.UK.rules!!, round = 25, normalBreak = 5, shiftMinutes = 8 * 60)
        assertEquals(listOf(meal), breaks.map { it.second })
        // Aimed an hour before the 6-hour deadline
        assertTrue("near 5 h, was ${breaks[0].first}", breaks[0].first in 285..330)
        assertEquals(20, breaks[0].third)
    }

    @Test
    fun germanyGetsThirtyThenFifteenOnALongDay() {
        val breaks = simulate(WorkShift.Preset.GERMANY.rules!!, round = 50, normalBreak = 10, shiftMinutes = 10 * 60)
        assertEquals(listOf(meal, meal), breaks.map { it.second })
        assertTrue("first by 6 h, was ${breaks[0].first}", breaks[0].first <= 360)
        assertTrue("second by 9 h, was ${breaks[1].first}", breaks[1].first <= 540)
        assertEquals(listOf(30, 15), breaks.map { it.third })
    }

    @Test
    fun spainGetsFifteenMinutesOnALongDay() {
        val breaks = simulate(WorkShift.Preset.SPAIN.rules!!, round = 25, normalBreak = 5, shiftMinutes = 7 * 60)
        assertEquals(listOf(meal), breaks.map { it.second })
        // The cycle's own 5-minute break is shorter, so the 15 minutes stand
        assertEquals(15, breaks[0].third)
    }

    @Test
    fun customRestsEveryTwoHoursWithNoMeal() {
        val rules = ShiftRules(restMinutes = 15, restEvery = 120, meals = emptyList())
        val breaks = simulate(rules, round = 25, normalBreak = 5, shiftMinutes = 8 * 60)
        assertEquals(4, breaks.size)
        assertTrue(breaks.all { it.second == rest && it.third == 15 })
        // Near 1 h, 3 h, 5 h and 7 h
        breaks.map { it.first }.zip(listOf(60, 180, 300, 420)).forEach { (at, mid) -> assertTrue("$at near $mid", at in mid - 20..mid + 20) }
    }

    @Test
    fun restsOffMeansNone() {
        val rules = california.copy(restMinutes = 0)
        assertTrue(simulate(rules, 25, 5, 8 * 60).none { it.second == rest })
    }

    @Test
    fun aMealDueLateIsStillTakenAtOnce() {
        // Rounds weren't running for a while: it's already past 5 h with no meal
        assertEquals(meal, ShiftMath.dueAfterRound(california, 320, 1, 0, 25, 5))
    }

    @Test
    fun mealComesBeforeARestDueAtTheSameTime() {
        assertEquals(meal, ShiftMath.dueAfterRound(california, 290, 0, 0, 25, 5))
        // …and the rest follows at the next round end
        assertEquals(rest, ShiftMath.dueAfterRound(california, 345, 0, 1, 25, 5))
    }

    @Test
    fun nothingEarlyInTheShift() {
        assertNull(ShiftMath.dueAfterRound(california, 25, 0, 0, 25, 5))
        assertNull(ShiftMath.dueAfterRound(california, 90, 0, 0, 25, 5))
    }

    @Test
    fun takeItNowOnlyWhenTheRoundWouldMakeItLate() {
        // 4 h 40 in, 25 min of round left: the meal would start after 5 h
        assertEquals(meal, ShiftMath.dueDuringRound(california, 280, 1, 0, 25))
        // 4 h 30 in, 25 min left: still in time after the round
        assertNull(ShiftMath.dueDuringRound(california, 270, 1, 0, 25))
        // The first rest would slip past the end of its 4-hour stretch
        assertEquals(rest, ShiftMath.dueDuringRound(california, 230, 0, 1, 25))
        assertNull(ShiftMath.dueDuringRound(california, 100, 0, 0, 25))
    }

    @Test
    fun presetFollowsTheRegion() {
        assertEquals(WorkShift.Preset.UK, WorkShift.regionalPreset("GB"))
        assertEquals(WorkShift.Preset.GERMANY, WorkShift.regionalPreset("de"))
        assertEquals(WorkShift.Preset.SPAIN, WorkShift.regionalPreset("ES"))
        assertEquals(WorkShift.Preset.CALIFORNIA, WorkShift.regionalPreset("US"))
    }
}
