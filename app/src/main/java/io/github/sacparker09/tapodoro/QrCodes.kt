package io.github.sacparker09.tapodoro

import android.content.Context
import androidx.core.content.edit
import java.security.SecureRandom

/**
 * Household QR codes: which keys this phone accepts, and what a scan does.
 *
 * Each phone has its own key (the one its "Create QR Code" codes carry). Another phone in the
 * house joins it once from "Read QR Code", after which codes with that key start and stop
 * rounds there too. Joining loosens a session, so it's refused while one runs; removing a key
 * or making a new one only tightens, so those are always allowed.
 */
object QrCodes {

    /** The single code every install shared before v1.5.0; now only explained, never accepted. */
    const val OLD_SHARED_CODE = "TAPBLOK_TOGGLE"

    // "key|name" per joined code
    private const val KEY_JOINED = "qr_joined_codes"

    /** This phone's household key, made the first time it's needed. */
    fun ownKey(context: Context): String {
        val prefs = AppSettings.prefs(context)
        // Older installs stored their printed code here ("TAPBLOK:<key>"); it stays valid
        prefs.getString(AppSettings.KEY_QR_TOKEN, null)
            ?.let { HouseholdCode.parse(it)?.key }
            ?.let { return it }
        return newOwnKey(context)
    }

    /** Replaces this phone's key; every code printed with the old one stops working here. */
    fun newOwnKey(context: Context): String {
        val bytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val key = bytes.joinToString("") { "%02x".format(it) }
        AppSettings.prefs(context).edit { putString(AppSettings.KEY_QR_TOKEN, HouseholdCode(key).encode()) }
        return key
    }

    /** Keys joined from other phones, with a name to show for each. */
    fun joined(context: Context): List<Pair<String, String>> =
        AppSettings.prefs(context).getStringSet(KEY_JOINED, emptySet()).orEmpty()
            .mapNotNull { entry ->
                val key = entry.substringBefore('|')
                if (HouseholdCode.isKey(key)) key to entry.substringAfter('|', "") else null
            }
            .sortedBy { it.second.lowercase() }

    enum class Trust { OWN, JOINED, UNKNOWN }

    fun trust(context: Context, key: String): Trust = when {
        key == ownKey(context) -> Trust.OWN
        joined(context).any { it.first == key } -> Trust.JOINED
        else -> Trust.UNKNOWN
    }

    /** Adds another phone's key. Returns false (and changes nothing) during a session. */
    fun join(context: Context, code: HouseholdCode): Boolean {
        if (isSessionActive(context)) return false
        if (trust(context, code.key) != Trust.UNKNOWN) return true
        val name = code.settings.label?.let { context.getString(R.string.qr_code_named, it) }
            ?: context.getString(R.string.qr_household_code, code.key.takeLast(4))
        val entries = AppSettings.prefs(context).getStringSet(KEY_JOINED, emptySet()).orEmpty() +
            "${code.key}|$name"
        AppSettings.prefs(context).edit { putStringSet(KEY_JOINED, entries) }
        return true
    }

    fun remove(context: Context, key: String) {
        val entries = AppSettings.prefs(context).getStringSet(KEY_JOINED, emptySet()).orEmpty()
            .filterNot { it.substringBefore('|') == key }.toSet()
        AppSettings.prefs(context).edit { putStringSet(KEY_JOINED, entries) }
    }

    /** A code for this phone's key carrying [settings]. */
    fun create(context: Context, settings: TagSettings): HouseholdCode =
        HouseholdCode(ownKey(context), settings)

    sealed interface ScanResult {
        /** A round started; [lengthFromCode] when the code chose its length. */
        data class Started(val code: HouseholdCode, val lengthFromCode: Boolean) : ScanResult
        data object Stopped : ScanResult
        /** Scanned during a break between rounds: the cycle ended. */
        data object CycleEnded : ScanResult
        /** A Tapodoro code this phone hasn't added; it can be added outside a session. */
        data class NotAdded(val code: HouseholdCode, val sessionActive: Boolean) : ScanResult
        data object OldSharedCode : ScanResult
        data object NotTapodoro : ScanResult
    }

    /**
     * Acts on a scan from inside Tapodoro: a trusted code stops a running session or starts a
     * round with its settings ([fallbackMinutes] when it sets no length). Returns null when
     * the scan was cancelled.
     */
    fun handleScan(context: Context, contents: String?, fallbackMinutes: Int): ScanResult? {
        if (contents == null) return null
        if (contents == OLD_SHARED_CODE) return ScanResult.OldSharedCode
        val code = HouseholdCode.parse(contents) ?: return ScanResult.NotTapodoro
        val active = isSessionActive(context)
        if (trust(context, code.key) == Trust.UNKNOWN) return ScanResult.NotAdded(code, active)
        if (active) {
            stopMonitoringSession(context)
            return ScanResult.Stopped
        }
        // During a break the code ends the cycle (the break screen has no one-tap end)
        if (FocusRestart.restartAt(context) > 0) {
            FocusRestart.endCycle(context)
            return ScanResult.CycleEnded
        }
        val fromCode = NfcTags.startRound(context, code.settings, fallbackMinutes)
        return ScanResult.Started(code, fromCode)
    }
}
