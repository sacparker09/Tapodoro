package io.github.sacparker09.tapodoro

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.edit

/**
 * How the phone itself alerts at the three moments that matter: vibrate, play a tone, both, or
 * neither, with the tone, its loudness and the vibration chosen in Settings. One setting covers
 * all three alerts unless the user turns on separate settings; an alert without its own value
 * then falls back to the shared one.
 *
 * Tones play on the alarm stream, like a kitchen timer: they're heard with the ringer on silent
 * and through Do Not Disturb (when alarms are allowed). The volume slider scales the phone's
 * alarm volume; it can't make the tone louder than that.
 */
object Alerts {

    enum class Kind(val key: String) {
        ROUND_OVER("round_over"),
        BREAK_ENDING("break_ending"),
        BREAK_OVER("break_over");
    }

    enum class Style(val vibrates: Boolean, val sounds: Boolean) {
        VIBRATE(true, false), SOUND(false, true), BOTH(true, true), SILENT(false, false)
    }

    /** Vibration patterns (off, on, off, on… in ms). */
    enum class Buzz(val pattern: LongArray) {
        GENTLE(longArrayOf(0, 150, 150, 150)),
        FIRM(longArrayOf(0, 400, 250, 400, 250, 400)),
        LONG(longArrayOf(0, 800, 300, 800, 300, 800))
    }

    /** One alert's settings, resolved (no fallbacks left). */
    data class Setting(val style: Style, val tone: Uri?, val volume: Float, val buzz: Buzz)

    private const val KEY_SEPARATE = "alerts_separate"
    private const val SCOPE_ALL = "all"
    // Kept short: a tone that loops (many alarm sounds do) stops here
    const val MAX_PLAY_MS = 6_000L
    const val DEFAULT_VOLUME = 0.7f

    fun isSeparate(context: Context): Boolean =
        AppSettings.prefs(context).getBoolean(KEY_SEPARATE, false)

    fun setSeparate(context: Context, on: Boolean) =
        AppSettings.prefs(context).edit { putBoolean(KEY_SEPARATE, on) }

    /** The scope a setting is read from and written to: one alert, or all of them (null). */
    private fun scope(kind: Kind?) = kind?.key ?: SCOPE_ALL

    // Before these settings, the phone only vibrated: gently before a break ends, firmly otherwise
    private fun defaultBuzz(kind: Kind?) = if (kind == Kind.BREAK_ENDING) Buzz.GENTLE else Buzz.FIRM

    /**
     * The settings shown for [kind] (null = all alerts). A single alert with nothing of its
     * own shows the shared value, so turning on separate settings starts from what was there.
     */
    fun setting(context: Context, kind: Kind?): Setting {
        val prefs = AppSettings.prefs(context)
        fun str(name: String): String? =
            prefs.getString("alert_${scope(kind)}_$name", null)
                ?: if (kind != null) prefs.getString("alert_${SCOPE_ALL}_$name", null) else null
        val volume = prefs.getFloat("alert_${scope(kind)}_volume", -1f).takeIf { it >= 0f }
            ?: (if (kind != null) prefs.getFloat("alert_${SCOPE_ALL}_volume", -1f).takeIf { it >= 0f } else null)
            ?: DEFAULT_VOLUME
        val style = str("style")?.let { runCatching { Style.valueOf(it) }.getOrNull() } ?: Style.VIBRATE
        val buzz = str("buzz")?.let { runCatching { Buzz.valueOf(it) }.getOrNull() } ?: defaultBuzz(kind)
        val tone = str("tone")?.takeIf { it.isNotEmpty() }?.let(Uri::parse)
        return Setting(style, tone, volume, buzz)
    }

    /** What actually fires for [kind]: its own setting when separate, otherwise the shared one. */
    fun effective(context: Context, kind: Kind): Setting {
        if (isSeparate(context)) return setting(context, kind)
        val shared = setting(context, null)
        // Until a shared buzz is picked, each alert keeps its old strength (gentle before a break ends)
        val pickedBuzz = AppSettings.prefs(context).contains("alert_${SCOPE_ALL}_buzz")
        return if (pickedBuzz) shared else shared.copy(buzz = defaultBuzz(kind))
    }

    fun setStyle(context: Context, kind: Kind?, style: Style) = put(context, kind, "style", style.name)
    fun setBuzz(context: Context, kind: Kind?, buzz: Buzz) = put(context, kind, "buzz", buzz.name)
    fun setTone(context: Context, kind: Kind?, tone: Uri?) = put(context, kind, "tone", tone?.toString() ?: "")
    fun setVolume(context: Context, kind: Kind?, volume: Float) =
        AppSettings.prefs(context).edit { putFloat("alert_${scope(kind)}_volume", volume.coerceIn(0f, 1f)) }

    private fun put(context: Context, kind: Kind?, name: String, value: String) =
        AppSettings.prefs(context).edit { putString("alert_${scope(kind)}_$name", value) }

    /** The tone played when none was picked. */
    fun defaultTone(): Uri = android.provider.Settings.System.DEFAULT_NOTIFICATION_URI

    /** "Chime", or "Default (Chime)" for the default; null when the tone can't be read. */
    fun toneName(context: Context, tone: Uri?): String? = runCatching {
        RingtoneManager.getRingtone(context, tone ?: defaultTone())?.getTitle(context)
    }.getOrNull()

    /**
     * Buzzes and/or plays the tone for [kind] on the phone. Returns how long the tone may play,
     * so a broadcast receiver can stay alive until it's done (0 when there's no tone).
     */
    fun fire(context: Context, kind: Kind): Long = play(context, effective(context, kind))

    /** Plays [setting] now: used by the alerts and by the Test button in Settings. */
    fun play(context: Context, setting: Setting): Long {
        if (setting.style.vibrates) vibratePattern(context, setting.buzz.pattern)
        if (!setting.style.sounds || setting.volume <= 0f) return 0L
        return if (playTone(context.applicationContext, setting.tone ?: defaultTone(), setting.volume)) MAX_PLAY_MS else 0L
    }

    // The one playing now: a new alert (or a second Test tap) replaces it
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())

    private fun playTone(context: Context, tone: Uri, volume: Float): Boolean {
        stop()
        val mp = MediaPlayer()
        return try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            mp.setDataSource(context, tone)
            // Squared: the slider's middle sounds like half as loud, not nearly full
            val level = volume * volume
            mp.setVolume(level, level)
            mp.setOnCompletionListener { stop() }
            mp.prepare()
            mp.start()
            player = mp
            handler.postDelayed(::stop, MAX_PLAY_MS)
            true
        } catch (e: Exception) {
            // A picked tone that was deleted, or one this app can't read
            Log.w("Alerts", "Could not play alert tone $tone", e)
            mp.release()
            if (tone != defaultTone()) playTone(context, defaultTone(), volume) else false
        }
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
    }
}

/**
 * Runs a pattern with alarm usage, so it still vibrates with the ringer on silent, like a
 * timer going off.
 */
internal fun vibratePattern(context: Context, pattern: LongArray) {
    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
    }
    if (vibrator == null || !vibrator.hasVibrator()) return
    when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> vibrator.vibrate(
            android.os.VibrationEffect.createWaveform(pattern, -1),
            android.os.VibrationAttributes.createForUsage(android.os.VibrationAttributes.USAGE_ALARM)
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> @Suppress("DEPRECATION") vibrator.vibrate(
            android.os.VibrationEffect.createWaveform(pattern, -1),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
        )
        else -> @Suppress("DEPRECATION") vibrator.vibrate(pattern, -1)
    }
}
