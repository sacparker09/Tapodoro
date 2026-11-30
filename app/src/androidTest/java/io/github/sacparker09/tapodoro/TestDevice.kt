package io.github.sacparker09.tapodoro

import android.content.Context
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import io.github.sacparker09.tapodoro.database.AppDatabase
import kotlinx.coroutines.runBlocking

/**
 * Shared setup for the on-device tests: permissions, a known starting state, and waiting
 * for things that happen on the app's own timers (the service polls once a second).
 */
object TestDevice {

    val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    val pkg: String get() = context.packageName

    /** Runs a shell command as the shell user (no pipes); returns its output. */
    fun shell(command: String): String {
        val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().use { it.readText() }
    }

    /** Grants what a session needs and wakes the screen, so nothing asks along the way. */
    fun prepare() {
        shell("appops set $pkg GET_USAGE_STATS allow")
        shell("appops set $pkg SYSTEM_ALERT_WINDOW allow")
        shell("pm grant $pkg android.permission.POST_NOTIFICATIONS")
        shell("input keyevent KEYCODE_WAKEUP")
        shell("wm dismiss-keyguard")
        shell("svc power stayon true")
        // Skip first-run setup, and don't cover other apps: the tests look at what's in front
        OnboardingActivity.markDone(context)
        AppSettings.prefs(context).edit()
            .putBoolean(AppSettings.KEY_OVERLAY_ENABLED, false)
            .putInt(AppSettings.KEY_OVERRIDE_SECONDS, AppSettings.DEFAULT_OVERRIDE_SECONDS)
            .putBoolean(AppSettings.KEY_STRICT_MODE, false)
            .commit()
        reset()
    }

    /** No session, no pending break, no blocked apps. */
    fun reset() {
        stopMonitoringSession(context)
        FocusRestart.endCycle(context)
        waitUntil(5_000) { !AppMonitoringService.isRunning }
        runBlocking { AppDatabase.getDatabase(context).blockedAppDao().deleteAll() }
        shell("input keyevent KEYCODE_HOME")
    }

    private var savedPrefs: Map<String, Map<String, *>>? = null
    private var savedBlocked: List<io.github.sacparker09.tapodoro.database.BlockedApp>? = null

    /**
     * Snapshot of every preferences file and the blocked-apps list, so a test run on a
     * personal phone leaves its settings, stats and blocked apps as they were.
     */
    fun saveUserState() {
        val dir = java.io.File(context.applicationInfo.dataDir, "shared_prefs")
        savedPrefs = dir.listFiles().orEmpty()
            .filter { it.name.endsWith(".xml") }
            .associate { file ->
                val name = file.name.removeSuffix(".xml")
                name to HashMap(context.getSharedPreferences(name, Context.MODE_PRIVATE).all)
            }
        savedBlocked = runBlocking { AppDatabase.getDatabase(context).blockedAppDao().getAllBlockedAppsList() }
    }

    @Suppress("UNCHECKED_CAST")
    fun restoreUserState() {
        val dir = java.io.File(context.applicationInfo.dataDir, "shared_prefs")
        val saved = savedPrefs ?: return
        // Files the test created get emptied too
        val names = saved.keys + dir.listFiles().orEmpty().filter { it.name.endsWith(".xml") }.map { it.name.removeSuffix(".xml") }
        names.forEach { name ->
            val editor = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
            saved[name]?.forEach { (key, value) ->
                when (value) {
                    is Boolean -> editor.putBoolean(key, value)
                    is Int -> editor.putInt(key, value)
                    is Long -> editor.putLong(key, value)
                    is Float -> editor.putFloat(key, value)
                    is String -> editor.putString(key, value)
                    is Set<*> -> editor.putStringSet(key, value as Set<String>)
                }
            }
            editor.commit()
        }
        savedBlocked?.let { apps ->
            runBlocking {
                val dao = AppDatabase.getDatabase(context).blockedAppDao()
                dao.deleteAll()
                dao.insertAll(apps)
            }
        }
        SessionSurfaces.refresh(context)
    }

    fun block(vararg packages: String) = runBlocking {
        val dao = AppDatabase.getDatabase(context).blockedAppDao()
        packages.forEach { dao.insert(io.github.sacparker09.tapodoro.database.BlockedApp(it)) }
    }

    /** The package of the activity in front, from the activity manager. */
    fun topPackage(): String? =
        Regex("""topResumedActivity=ActivityRecord\{\S+ \S+ ([\w.]+)/""")
            .find(shell("dumpsys activity activities"))?.groupValues?.get(1)

    fun topActivity(): String? =
        Regex("""topResumedActivity=ActivityRecord\{\S+ \S+ ([\w.]+/[\w.$]+)""")
            .find(shell("dumpsys activity activities"))?.groupValues?.get(1)

    fun waitUntil(timeoutMs: Long, condition: () -> Boolean): Boolean {
        val end = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < end) {
            if (condition()) return true
            SystemClock.sleep(200)
        }
        return condition()
    }

    /** True if [condition] stays true for the whole of [durationMs]. */
    fun holdsFor(durationMs: Long, condition: () -> Boolean): Boolean {
        val end = SystemClock.uptimeMillis() + durationMs
        while (SystemClock.uptimeMillis() < end) {
            if (!condition()) return false
            SystemClock.sleep(500)
        }
        return condition()
    }
}
