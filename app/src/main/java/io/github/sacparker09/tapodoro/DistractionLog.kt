package io.github.sacparker09.tapodoro

import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.edit

/**
 * Which blocked apps were opened during a focus round, and how often. The running round's
 * counts reset when a round starts; when it ends they're kept as "last round" for the break
 * screen and added to today's total. Stored on the device only.
 */
object DistractionLog {

    private const val KEY_ROUND = "round_blocked_apps"
    private const val KEY_LAST_ROUND = "last_round_blocked_apps"

    /** Counts one blocked opening of [packageName] in the running round. */
    fun record(context: Context, packageName: String) {
        val prefs = AppSettings.prefs(context)
        val counts = decode(prefs.getString(KEY_ROUND, null)).toMutableMap()
        counts[packageName] = (counts[packageName] ?: 0) + 1
        prefs.edit {
            putString(KEY_ROUND, encode(counts))
            putInt(AppSettings.KEY_BLOCKED_ATTEMPTS, counts.values.sum())
        }
        // The watch shows the round's blocked count
        GarminLink.push(context)
    }

    /** A new round starts with a clean log. */
    fun startRound(context: Context) {
        AppSettings.prefs(context).edit {
            remove(KEY_ROUND)
            putInt(AppSettings.KEY_BLOCKED_ATTEMPTS, 0)
        }
    }

    /** The round ran to the end: keep its log for the break screen, add it to today. */
    fun finishRound(context: Context) {
        val prefs = AppSettings.prefs(context)
        val round = prefs.getString(KEY_ROUND, null)
        prefs.edit { putString(KEY_LAST_ROUND, round ?: "") }
        FocusStats.recordBlocked(context, decode(round))
    }

    /** The finished round's blocked openings per app, most first. */
    fun lastRound(context: Context): List<Pair<String, Int>> =
        sorted(decode(AppSettings.prefs(context).getString(KEY_LAST_ROUND, null)))

    /** "No blocked apps opened" or "Blocked 3 times: YouTube ×2, Chrome". */
    fun summary(context: Context, log: List<Pair<String, Int>>): String {
        val total = log.sumOf { it.second }
        if (total == 0) return context.getString(R.string.distraction_none_this_round)
        val pm = context.packageManager
        val apps = log.take(3).joinToString(", ") { (pkg, n) ->
            if (n > 1) context.getString(R.string.distraction_app_times, appLabel(pm, pkg), n) else appLabel(pm, pkg)
        } + if (log.size > 3) ", …" else ""
        return context.resources.getQuantityString(R.plurals.distraction_blocked_this_round, total, total, apps)
    }

    /** The app's name as the launcher shows it, or the package name if it's gone. */
    fun appLabel(context: Context, pkg: String): String = appLabel(context.packageManager, pkg)

    private fun appLabel(pm: PackageManager, pkg: String): String = runCatching {
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    // "pkg=count" lines; package names never hold '=' or line breaks
    internal fun encode(counts: Map<String, Int>): String =
        counts.entries.joinToString("\n") { "${it.key}=${it.value}" }

    internal fun decode(text: String?): Map<String, Int> =
        text.orEmpty().lineSequence().mapNotNull { line ->
            val pkg = line.substringBefore('=', "")
            val n = line.substringAfter('=', "").toIntOrNull()
            if (pkg.isNotBlank() && n != null && n > 0) pkg to n else null
        }.toMap()

    internal fun sorted(counts: Map<String, Int>): List<Pair<String, Int>> =
        counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key to it.value }
}
