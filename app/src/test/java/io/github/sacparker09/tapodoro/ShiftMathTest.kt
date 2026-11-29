package io.github.sacparker09.tapodoro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShiftMathTest {

    private val rest = WorkShift.Kind.REST
    private val meal = WorkShift.Kind.MEAL

    /**
     * Runs a whole shift of back-to-back rounds and returns (minute the break started, kind)
     * for every rest and meal it arranged.
     */
    private fun simulate(round: Int, normalBreak: Int, shiftMinutes: Int): List<Pair<Int, WorkShift.Kind>> {
        val out = mutableListOf<Pair<Int, WorkShift.Kind>>()
        var t = 0
        var rests = 0
        var meals = 0
        while (true) {
            t += round // the round
            if (t >= shiftMinutes) break
            val kind = ShiftMath.dueAfterRound(t, rests, meals, round, normalBreak)
            if (kind == meal) meals++ else if (kind == rest) rests++
            if (kind != null) out += t to kind
            t += maxOf(normalBreak, kind?.minutes ?: 0)
        }
        return out
    }

    @Test
    fun eightHourDayWith25MinuteRounds() {
        val breaks = simulate(round = 25, normalBreak = 5, shiftMinutes = 8 * 60)
        assertEquals(listOf(rest, meal, rest), breaks.map { it.second })
        val (firstRest, mealAt, secondRest) = breaks.map { it.first }
        assertTrue("first rest near 2 h, was $firstRest", firstRest in 105..135)
        assertTrue("meal starts by the end of hour 5, was $mealAt", mealAt in 240..300)
        assertTrue("second rest near 6 h, was $secondRest", secondRest in 345..375)
    }

    @Test
    fun eightHourDayWithHourLongRounds() {
        val breaks = simulate(round = 60, normalBreak = 10, shiftMinutes = 8 * 60)
        assertEquals(listOf(rest, meal, rest), breaks.map { it.second })
        val mealAt = breaks.first { it.second == meal }.first
        assertTrue("meal starts by the end of hour 5, was $mealAt", mealAt <= 300)
        // Each rest falls inside its own 4-hour stretch
        val rests = breaks.filter { it.second == rest }.map { it.first }
        assertTrue(rests[0] < 240 && rests[1] in 240 until 480)
    }

    @Test
    fun twelveHourDayGetsTwoMealsAndThreeRests() {
        val breaks = simulate(round = 25, normalBreak = 5, shiftMinutes = 12 * 60)
        assertEquals(2, breaks.count { it.second == meal })
        assertEquals(3, breaks.count { it.second == rest })
        val secondMeal = breaks.filter { it.second == meal }[1].first
        assertTrue("second meal by the end of hour 10, was $secondMeal", secondMeal <= 600)
    }

    @Test
    fun shortShiftHasNoMeal() {
        val breaks = simulate(round = 25, normalBreak = 5, shiftMinutes = 4 * 60)
        assertEquals(listOf(rest), breaks.map { it.second })
    }

    @Test
    fun aMealDueLateIsStillTakenAtOnce() {
        // Rounds weren't running for a while: it's already past 5 h with no meal
        assertEquals(meal, ShiftMath.dueAfterRound(320, 1, 0, 25, 5))
    }

    @Test
    fun mealComesBeforeARestDueAtTheSameTime() {
        assertEquals(meal, ShiftMath.dueAfterRound(290, 0, 0, 25, 5))
        // …and the rest follows at the next round end
        assertEquals(rest, ShiftMath.dueAfterRound(345, 0, 1, 25, 5))
    }

    @Test
    fun nothingEarlyInTheShift() {
        assertNull(ShiftMath.dueAfterRound(25, 0, 0, 25, 5))
        assertNull(ShiftMath.dueAfterRound(90, 0, 0, 25, 5))
    }

    @Test
    fun takeItNowOnlyWhenTheRoundWouldMakeItLate() {
        // 4 h 40 in, 25 min of round left: the meal would start after 5 h
        assertEquals(meal, ShiftMath.dueDuringRound(280, 1, 0, 25))
        // 4 h 30 in, 25 min left: still in time after the round
        assertNull(ShiftMath.dueDuringRound(270, 1, 0, 25))
        // The first rest would slip past the end of its 4-hour stretch
        assertEquals(rest, ShiftMath.dueDuringRound(230, 0, 1, 25))
        assertNull(ShiftMath.dueDuringRound(100, 0, 0, 25))
    }
}
