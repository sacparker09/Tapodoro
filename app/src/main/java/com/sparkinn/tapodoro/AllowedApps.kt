package com.sparkinn.tapodoro

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Which apps can be used during focus. Every app with a home-screen icon is blocked except the
 * ones the user allows and the ones the phone needs ([ALWAYS_ALLOWED], clock apps, launchers,
 * Tapodoro). Apps installed later are blocked too until allowed.
 *
 * This replaced a list of blocked apps; [migrate] turns that list into the allowed one once.
 */
object AllowedApps {

    const val KEY_ALLOWED = "allowed_apps"
    private const val KEY_MIGRATED = "allowed_apps_migrated"
    private const val TAG = "AllowedApps"

    /** Never blocked, and not offered in the picker: calls, texts, the camera, Settings, system screens. */
    val ALWAYS_ALLOWED = setOf(
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.android.dialer",
        "com.sonyericsson.android.socialphonebook",
        "com.android.systemui",
        "com.google.android.apps.nexuslauncher",
        "com.sec.android.app.launcher",
        "com.android.settings",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.android.messaging"
    ) + SessionCover.ALWAYS_ALLOWED

    /** The apps the user has allowed. */
    fun chosen(context: Context): Set<String> =
        AppSettings.prefs(context).getStringSet(KEY_ALLOWED, emptySet()).orEmpty()

    fun setChosen(context: Context, packages: Set<String>) {
        AppSettings.prefs(context).edit { putStringSet(KEY_ALLOWED, HashSet(packages)) }
    }

    /** Usable during focus whatever the user picked. */
    fun isAlwaysAllowed(context: Context, pkg: String): Boolean =
        pkg == context.packageName || pkg in ALWAYS_ALLOWED || pkg in NeverBlocked.alarmApps(context) ||
            pkg in homeApps(context)

    fun isAllowed(context: Context, pkg: String): Boolean =
        isAlwaysAllowed(context, pkg) || pkg in chosen(context)

    // Whether a package has a home-screen icon; asked every second by the session, so remembered
    private val launchable = ConcurrentHashMap<String, Boolean>()

    /**
     * Blocked during focus: an app with a home-screen icon that isn't allowed. Screens without
     * an icon (sign-in, payment and permission screens other apps open) are never blocked.
     */
    fun isBlocked(context: Context, pkg: String): Boolean {
        if (isAllowed(context, pkg)) return false
        return isLaunchable(context, pkg)
    }

    /**
     * Whether a screen from [pkg] is an app of its own. A screen from an app without a
     * home-screen icon (Google sign-in, the photo or file picker, a payment sheet) is one that
     * the app in front opened, so it counts as that app: the cover mustn't come up over it in an
     * allowed app. Home screens and always-allowed apps (the in-call screen) always count.
     */
    fun isOwnApp(context: Context, pkg: String): Boolean =
        isAllowed(context, pkg) || isLaunchable(context, pkg)

    private fun isLaunchable(context: Context, pkg: String): Boolean =
        launchable.getOrPut(pkg) { context.packageManager.getLaunchIntentForPackage(pkg) != null }

    /** The apps the picker offers: everything with a home-screen icon that isn't always allowed. */
    fun choosable(context: Context): List<AppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (isAlwaysAllowed(context, pkg) || pkg in NeverBlocked.CLOCK_APPS) return@mapNotNull null
                runCatching { AppInfo(appName = info.loadLabel(pm).toString(), packageName = pkg) }
                    .onFailure { Log.w(TAG, "Skipping $pkg: ${it.message}") }
                    .getOrNull()
            }
            // One entry per launcher activity: packages with several would repeat
            .distinctBy { it.packageName }
            .sortedBy { it.appName.lowercase() }
    }

    private fun homeApps(context: Context): Set<String> =
        homeAppsCache ?: context.packageManager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            .mapNotNull { it.activityInfo?.packageName }
            .toSet()
            .also { homeAppsCache = it }

    @Volatile private var homeAppsCache: Set<String>? = null

    /**
     * Once, at start-up: a phone that had a blocked list keeps the same apps usable, by allowing
     * everything that wasn't on it. A new install starts with nothing allowed.
     */
    fun migrate(app: App) {
        val prefs = AppSettings.prefs(app)
        if (prefs.getBoolean(KEY_MIGRATED, false)) return
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                if (!prefs.contains(KEY_ALLOWED)) {
                    val blocked = app.database.blockedAppDao().getAllBlockedAppsList().map { it.packageName }.toSet()
                    val allowed = if (blocked.isEmpty()) emptySet()
                        else choosable(app).map { it.packageName }.filter { it !in blocked }.toSet()
                    setChosen(app, allowed)
                    Log.i(TAG, "Moved ${blocked.size} blocked apps to ${allowed.size} allowed")
                }
                prefs.edit { putBoolean(KEY_MIGRATED, true) }
            }.onFailure { Log.w(TAG, "Couldn't move the blocked list", it) }
        }
    }
}
