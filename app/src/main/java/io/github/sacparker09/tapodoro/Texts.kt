package io.github.sacparker09.tapodoro

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Wording shared by several screens, built from string resources so it can be translated. */
object Texts {

    /** "30s" or "3m" for a hold or unlock length. */
    fun shortDuration(context: Context, seconds: Int): String =
        if (seconds % 60 == 0) context.getString(R.string.duration_minutes_short, seconds / 60)
        else context.getString(R.string.duration_seconds_short, seconds)

    /** "30 seconds" or "3 minutes", for screen readers */
    fun spokenDuration(context: Context, seconds: Int): String =
        if (seconds % 60 == 0) context.resources.getQuantityString(R.plurals.spoken_minutes, seconds / 60, seconds / 60)
        else context.resources.getQuantityString(R.plurals.spoken_seconds, seconds, seconds)

    /** "25 min" */
    fun minutes(context: Context, minutes: Int): String =
        context.getString(R.string.duration_minutes, minutes)

    /** "1 round", "4 rounds" */
    fun rounds(context: Context, rounds: Int): String =
        context.resources.getQuantityString(R.plurals.rounds_count, rounds, rounds)

    /** Monday … Sunday as one-letter names in the phone's language ("M", "T", …). */
    fun narrowWeekdaysMondayFirst(): List<String> {
        val format = SimpleDateFormat("EEEEE", Locale.getDefault())
        val cal = Calendar.getInstance().apply { set(Calendar.DAY_OF_WEEK, Calendar.MONDAY) }
        return List(7) { format.format(cal.time).also { cal.add(Calendar.DAY_OF_YEAR, 1) } }
    }
}

@Composable
fun shortDuration(seconds: Int): String = Texts.shortDuration(LocalContext.current, seconds)

@Composable
fun minutesText(minutes: Int): String = Texts.minutes(LocalContext.current, minutes)

@Composable
fun roundsText(rounds: Int): String = Texts.rounds(LocalContext.current, rounds)
