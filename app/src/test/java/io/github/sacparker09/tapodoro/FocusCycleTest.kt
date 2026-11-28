package io.github.sacparker09.tapodoro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusCycleTest {

    @Test
    fun roundNumbersCountUpThenStartOver() {
        // Rounds done 0..8 in a 4-round cycle: round 1, 2, 3, 4, then 1 again
        val numbers = (0..8).map { CycleMath.currentNumber(it, 4) }
        assertEquals(listOf(1, 2, 3, 4, 1, 2, 3, 4, 1), numbers)
    }

    @Test
    fun longBreakComesAfterTheLastRoundOfEachCycle() {
        val due = (0..9).filter { CycleMath.isLongBreakDue(it, 4) }
        assertEquals(listOf(4, 8), due)
    }

    @Test
    fun noLongBreakBeforeAnyRound() {
        assertFalse(CycleMath.isLongBreakDue(0, 3))
    }

    @Test
    fun longBreakFollowsTheCycleLength() {
        assertTrue(CycleMath.isLongBreakDue(3, 3))
        assertFalse(CycleMath.isLongBreakDue(3, 5))
        assertTrue(CycleMath.isLongBreakDue(5, 5))
    }

    @Test
    fun breakLengthDependsOnWhereTheCycleIs() {
        assertEquals(5, CycleMath.nextBreakMinutes(completed = 1, every = 4, shortBreak = 5, longBreak = 15))
        assertEquals(5, CycleMath.nextBreakMinutes(completed = 3, every = 4, shortBreak = 5, longBreak = 15))
        assertEquals(15, CycleMath.nextBreakMinutes(completed = 4, every = 4, shortBreak = 5, longBreak = 15))
        assertEquals(5, CycleMath.nextBreakMinutes(completed = 5, every = 4, shortBreak = 5, longBreak = 15))
    }

    @Test
    fun potFillsOneLevelPerRound() {
        assertEquals(0, CycleMath.potLevel(0, 4, onLongBreak = false))
        assertEquals(1, CycleMath.potLevel(1, 4, onLongBreak = false))
        assertEquals(3, CycleMath.potLevel(3, 4, onLongBreak = false))
    }

    @Test
    fun potStaysFullThroughTheLongBreakThenEmpties() {
        assertEquals(4, CycleMath.potLevel(4, 4, onLongBreak = true))
        // Next cycle's first round is running: the pot starts again
        assertEquals(0, CycleMath.potLevel(4, 4, onLongBreak = false))
        assertEquals(1, CycleMath.potLevel(5, 4, onLongBreak = false))
    }

    @Test
    fun streakCountsDaysInARow() {
        assertEquals(3, FocusStats.streakOf(sequenceOf(2, 1, 4, 0, 5)))
    }

    @Test
    fun todayWithoutRoundsDoesNotBreakTheStreak() {
        assertEquals(2, FocusStats.streakOf(sequenceOf(0, 3, 1, 0, 2)))
    }

    @Test
    fun aMissedDayEndsTheStreak() {
        assertEquals(0, FocusStats.streakOf(sequenceOf(0, 0, 4, 4)))
        assertEquals(1, FocusStats.streakOf(sequenceOf(1, 0, 4, 4)))
    }

    @Test
    fun streakStopsReadingAtTheFirstGap() {
        var read = 0
        val days = generateSequence { read++; if (read <= 3) 1 else 0 }
        assertEquals(3, FocusStats.streakOf(days.take(1000)))
        assertEquals(4, read)
    }

    @Test
    fun oldSuggestedLabelsMakeWayForNewOnes() {
        assertEquals(
            listOf("Work", "Study", "Homework", "Chores", "Reading"),
            RoundLabels.mergeStarters(listOf("Work", "Study", "Writing", "Reading"))
        )
    }

    @Test
    fun labelMergeIgnoresCaseAndKeepsTheLimit() {
        val merged = RoundLabels.mergeStarters(listOf("homework") + (1..10).map { "L$it" })
        assertEquals(RoundLabels.MAX_LABELS, merged.size)
        assertEquals(1, merged.count { it.equals("Homework", ignoreCase = true) })
    }

    @Test
    fun emergencyHoldSnapsToAnOffer() {
        assertEquals(30, AppSettings.snapOverride(10))
        assertEquals(60, AppSettings.snapOverride(45))
        assertEquals(180, AppSettings.snapOverride(180))
        // Older versions allowed up to 15 minutes; those become the longest option
        assertEquals(180, AppSettings.snapOverride(900))
    }
}
