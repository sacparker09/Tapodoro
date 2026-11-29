package io.github.sacparker09.tapodoro

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Not a test: makes the store and README screenshots, with demo history in the app's
 * language. Skipped unless asked for, so CI never runs it:
 *
 *   adb shell am instrument -w -e screenshots <locale> \
 *     -e class io.github.sacparker09.tapodoro.StoreScreenshots \
 *     io.github.sacparker09.tapodoro.test/androidx.test.runner.AndroidJUnitRunner
 *
 * Set the app's language first (cmd locale set-app-locales …). The PNGs land in the app's
 * external files dir, under shots/<locale>/.
 */
@RunWith(AndroidJUnit4::class)
class StoreScreenshots {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val context get() = TestDevice.context

    @Test
    fun takeScreenshots() {
        val locale = InstrumentationRegistry.getArguments().getString("screenshots")
        assumeTrue("screenshots not requested", locale != null)
        val out = File(context.getExternalFilesDir(null), "shots/$locale").apply { deleteRecursively(); mkdirs() }

        TestDevice.prepare()
        // No work shift left over from earlier runs
        WorkShift.end(context)
        AppSettings.prefs(context).edit().putBoolean(WorkShift.KEY_ENABLED, false).commit()
        val labels = starterLabels(Locale.forLanguageTag(locale!!))
        seedHistory(labels)

        // Main screen, ready to start
        open(MainActivity::class.java)
        shot(out, "01_main")

        // A round running
        startTimedSession(context, 25)
        TestDevice.waitUntil(5_000) { AppMonitoringService.isRunning }
        open(MainActivity::class.java)
        shot(out, "02_focusing")

        // A blocked app opened during the round
        TestDevice.block("com.android.chrome")
        context.packageManager.getLaunchIntentForPackage("com.android.chrome")
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { context.startActivity(it) }
        TestDevice.waitUntil(8_000) { TestDevice.topActivity()?.endsWith(".BlockingActivity") == true }
        SystemClock.sleep(1_500)
        shot(out, "03_blocked")
        TestDevice.reset()

        // The break after a finished round: a round that has just run out, picked up on opening
        val now = System.currentTimeMillis()
        AppSettings.prefs(context).edit()
            .putBoolean(AppSettings.KEY_MONITORING_ACTIVE, true)
            .putLong(AppSettings.KEY_SESSION_STARTED_AT, now - 26 * 60_000L)
            .putLong(AppSettings.KEY_SESSION_END_AT, now - 30_000L)
            .putInt(AppSettings.KEY_LAST_SESSION_MINUTES, 25)
            .putString(AppSettings.KEY_SESSION_LABEL, labels[1])
            .commit()
        open(MainActivity::class.java, settle = 2_000)
        TestDevice.waitUntil(10_000) { TestDevice.topActivity()?.endsWith(".SessionEndActivity") == true }
        SystemClock.sleep(3_000) // the pour animation
        shot(out, "04_break")
        TestDevice.reset()

        open(QrCodeActivity::class.java)
        shot(out, "06_qr")

        open(ReportsActivity::class.java)
        shot(out, "07_reports")

        open(AppSelectionActivity::class.java)
        shot(out, "09_app_selection")

        // A work shift three hours in, the meal coming up
        AppSettings.prefs(context).edit()
            .putBoolean(WorkShift.KEY_ENABLED, true)
            .putString("shift_preset", WorkShift.Preset.CALIFORNIA.name)
            .commit()
        WorkShift.start(context)
        AppSettings.prefs(context).edit()
            .putLong(WorkShift.KEY_STARTED_AT, System.currentTimeMillis() - (3 * 60 + 25) * 60_000L)
            .putInt(WorkShift.KEY_RESTS, 1)
            .commit()
        open(MainActivity::class.java)
        device.swipe(540, 1700, 540, 900, 30)
        SystemClock.sleep(1_000)
        shot(out, "08_shift")
        WorkShift.end(context)
        AppSettings.prefs(context).edit().putBoolean(WorkShift.KEY_ENABLED, false).commit()
        TestDevice.reset()
    }

    private fun open(activity: Class<*>, settle: Long = 4_000) {
        context.startActivity(Intent(context, activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        SystemClock.sleep(settle)
    }

    private fun shot(dir: File, name: String) {
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun starterLabels(locale: Locale): List<String> {
        val config = Configuration(context.resources.configuration).apply { setLocale(locale) }
        return context.createConfigurationContext(config).resources.getStringArray(R.array.starter_labels).toList()
    }

    /** 30 days of rounds across the first three labels, with a few blocked apps, ending today. */
    private fun seedHistory(labels: List<String>) {
        val stats = context.getSharedPreferences("focus_stats", Context.MODE_PRIVATE)
        val rounds = listOf(5, 4, 6, 3, 7, 5, 0, 6, 4, 5, 8, 3, 4, 6, 0, 5, 4, 6, 7, 3, 5, 4, 6, 2, 5, 0, 4, 6, 5, 3)
        val editor = stats.edit().clear()
        val cal = Calendar.getInstance()
        rounds.forEachIndexed { daysAgo, n ->
            val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
            if (n > 0) {
                editor.putInt("r_$day", n).putInt("m_$day", n * 25)
                val perLabel = IntArray(3)
                repeat(n) { r -> perLabel[(daysAgo + r) % 3] += 25 }
                perLabel.forEachIndexed { i, m -> if (m > 0) editor.putInt("l_${day}_${labels[i]}", m) }
                val blocked = (daysAgo * 7) % 3
                if (blocked > 0) {
                    editor.putInt("b_$day", blocked).putInt("a_${day}_com.android.chrome", blocked)
                }
            }
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        editor.commit()
        AppSettings.prefs(context).edit()
            .putString(AppSettings.KEY_LABELS, labels.joinToString("\n"))
            .putBoolean("round_labels_starters_v2", true)
            .remove("round_label_colors")
            .putString(AppSettings.KEY_SELECTED_LABEL, labels[1])
            .putInt(AppSettings.KEY_WEEKLY_GOAL, 40)
            .putBoolean(AppSettings.KEY_CYCLE_ENABLED, true)
            .commit()
        // Earlier runs' rounds shouldn't add to the cycle count
        FocusCycle.reset(context)
    }
}
