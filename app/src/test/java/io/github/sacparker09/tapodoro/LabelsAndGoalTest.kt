package io.github.sacparker09.tapodoro

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class LabelsAndGoalTest {

    @Test
    fun labelsGetTheFirstFreeColours() {
        assertEquals(
            mapOf("Work" to 0, "Study" to 1, "Homework" to 2),
            RoundLabels.assignSlots(listOf("Work", "Study", "Homework"), emptyMap())
        )
    }

    @Test
    fun chosenColoursAreKeptAndOthersFillTheGaps() {
        val slots = RoundLabels.assignSlots(
            listOf("Work", "Study", "Homework"),
            mapOf("Study" to 0, "Homework" to 5)
        )
        assertEquals(mapOf("Study" to 0, "Homework" to 5, "Work" to 1), slots)
    }

    @Test
    fun coloursForLabelsNoLongerListedAreIgnored() {
        val slots = RoundLabels.assignSlots(listOf("Work"), mapOf("Gone" to 0))
        assertEquals(mapOf("Work" to 0), slots)
    }

    @Test
    fun moreLabelsThanColoursWrapAround() {
        val labels = (1..10).map { "L$it" }
        val slots = RoundLabels.assignSlots(labels, emptyMap())
        assertEquals((0 until 8).toList(), labels.take(8).map { slots.getValue(it) })
        assertEquals(10, slots.size)
        assertEquals(true, slots.values.all { it in 0 until RoundLabels.COLOR_SLOTS })
    }

    @Test
    fun weekStartsOnThePhonesFirstDay() {
        // Monday-first week
        assertEquals(0, FocusStats.daysSinceWeekStart(Calendar.MONDAY, Calendar.MONDAY))
        assertEquals(2, FocusStats.daysSinceWeekStart(Calendar.WEDNESDAY, Calendar.MONDAY))
        assertEquals(6, FocusStats.daysSinceWeekStart(Calendar.SUNDAY, Calendar.MONDAY))
        // Sunday-first week
        assertEquals(0, FocusStats.daysSinceWeekStart(Calendar.SUNDAY, Calendar.SUNDAY))
        assertEquals(6, FocusStats.daysSinceWeekStart(Calendar.SATURDAY, Calendar.SUNDAY))
    }
}
