package io.github.sacparker09.tapodoro

import org.junit.Assert.assertEquals
import org.junit.Test

class ReportsExportTest {

    private val stored = mapOf(
        "r_2026-10-30" to 2, "m_2026-10-30" to 50, "l_2026-10-30_Work" to 50,
        "r_2026-11-02" to 1, "m_2026-11-02" to 25, "b_2026-11-02" to 3,
        "l_2026-11-02_Say \"hi\", Bob" to 25, "a_2026-11-02_com.example.game" to 3,
        "r_2026-11-28" to 3, "m_2026-11-28" to 75, "l_2026-11-28_Work" to 50,
        // Not history: ignored
        "round_labels_starters_v2" to true, "x" to 1
    )

    private val headers = FocusStats.CsvHeaders("Date", "Rounds", "Focus minutes", "Blocked") { "$it (min)" }

    @Test
    fun monthTotalsAddUpDaysByMonth() {
        val t = FocusStats.monthTotals(stored, setOf("2026-10", "2026-11"))
        assertEquals(mapOf("r" to 2, "m" to 50), t.months["2026-10"])
        assertEquals(mapOf("r" to 4, "m" to 100, "b" to 3), t.months["2026-11"])
        assertEquals(mapOf("Work" to 50, "Say \"hi\", Bob" to 25), t.monthLabels["2026-11"])
        assertEquals(100, t.labels["Work"])
        assertEquals(3, t.apps["com.example.game"])
    }

    @Test
    fun monthTotalsSkipMonthsOutsideTheRange() {
        val t = FocusStats.monthTotals(stored, setOf("2026-11"))
        assertEquals(null, t.months["2026-10"])
        assertEquals(50, t.labels["Work"])
    }

    @Test
    fun csvHasOneRowPerDayAndAColumnPerLabel() {
        val lines = FocusStats.csvOf(stored, headers).split("\r\n").filter { it.isNotEmpty() }
        assertEquals(
            listOf(
                // Labels with the most time first; a name with a comma or quotes is quoted
                "Date,Rounds,Focus minutes,Blocked,Work (min),\"Say \"\"hi\"\", Bob (min)\"",
                "2026-10-30,2,50,0,50,0",
                "2026-11-02,1,25,3,0,25",
                "2026-11-28,3,75,0,50,0"
            ),
            lines
        )
    }

    @Test
    fun csvAddsShiftColumnsOnlyWhenThereAreShifts() {
        val withShift = stored + mapOf("s_2026-11-28" to 480, "t_2026-11-28" to 2, "e_2026-11-28" to 1)
        val lines = FocusStats.csvOf(withShift, headers).split("\r\n").filter { it.isNotEmpty() }
        assertEquals("Date,Rounds,Focus minutes,Blocked,Shift minutes,Rest breaks,Main breaks,Work (min),\"Say \"\"hi\"\", Bob (min)\"", lines[0])
        assertEquals("2026-11-28,3,75,0,480,2,1,50,0", lines[3])
        assertEquals("2026-10-30,2,50,0,0,0,0,50,0", lines[1])
    }

    @Test
    fun monthTotalsIncludeShifts() {
        val t = FocusStats.monthTotals(mapOf("s_2026-11-02" to 480, "s_2026-11-03" to 450, "t_2026-11-02" to 2, "e_2026-11-03" to 1), setOf("2026-11"))
        assertEquals(mapOf("s" to 930, "t" to 2, "e" to 1), t.months["2026-11"])
    }

    @Test
    fun csvOfNoHistoryIsJustTheHeader() {
        assertEquals("Date,Rounds,Focus minutes,Blocked\r\n", FocusStats.csvOf(emptyMap<String, Any>(), headers))
    }
}
