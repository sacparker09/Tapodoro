package io.github.sacparker09.tapodoro

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.widget.TextViewCompat

/**
 * Full-screen lock screen shown over everything during a session: a countdown to the
 * session's end plus the user's allowed apps. It lifts while an allowed app (or Tapodoro,
 * a call, the camera, an alarm) is in front, during breaks, and for 30 seconds after minimizing.
 * All methods except [onForeground] must run on the main thread.
 */
class SessionCover(private val context: Context) {

    companion object {
        /** The all-apps page goes back to the countdown after this long without a touch. */
        private const val ALL_APPS_IDLE_MS = 20_000L

        /** Never covered: Tapodoro's own block screen is handled via the package check. */
        val ALWAYS_ALLOWED = setOf(
            // Calls, including the in-call screen
            "com.google.android.dialer",
            "com.samsung.android.dialer",
            "com.android.dialer",
            "com.android.server.telecom",
            "com.android.incallui",
            "com.samsung.android.incallui",
            // Messages: texts can't be blocked (the picker leaves them out), so don't cover them either
            "com.google.android.apps.messaging",
            "com.samsung.android.messaging",
            "com.android.messaging",
            // Emergency info and SOS
            "com.android.emergency",
            "com.google.android.apps.safetyhub",
            // Camera apps: the website promises the camera can never be blocked
            "com.android.camera",
            "com.android.camera2",
            "com.google.android.GoogleCamera",
            "com.sec.android.app.camera",
            "com.oneplus.camera",
            "com.oplus.camera",
            "com.xiaomi.camera",
            "com.huawei.camera",
            "com.motorola.camera3",
            "org.codeaurora.snapcam",
            "com.sonymobile.photopro",
            "com.asus.camera"
        )

        /**
         * System dialogs another app opens (permissions, share sheet, app picker, installs).
         * They count as the app behind them, so one opened by a blocked app still gets the
         * block screen. Android hides overlays over these dialogs, so the cover can't help.
         */
        val SYSTEM_DIALOGS = setOf(
            "android", // the app picker (ResolverActivity)
            "com.google.android.permissioncontroller",
            "com.android.permissioncontroller",
            "com.android.intentresolver",
            "com.google.android.packageinstaller",
            "com.android.packageinstaller"
        )

        // Usage events lag a launch by up to a second; don't re-cover in that window
        private const val LAUNCH_GRACE_MS = 3_000L
        private const val TICK_MS = 1_000L
        private const val SCREEN_OFF_TICK_MS = 15_000L

        // Brand palette from the launcher icon (see ui/theme/Color.kt)
        private const val COLOR_BG = 0xFF0E1A2B.toInt()
        private const val COLOR_TEXT = 0xFFFFFFFF.toInt()
        private const val COLOR_MUTED = 0xFFB9C3D1.toInt()
        private const val COLOR_ACCENT = 0xFFFF7A4D.toInt()
    }

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())

    private var view: View? = null
    private var countdownView: TextView? = null
    private var endsView: TextView? = null

    private var active = false
    private var minimizedUntil = 0L
    private var launchedAt = 0L
    private var foreground: String? = null
    // False until the service has checked what's in front: covering before that flashes the cover
    // over Tapodoro itself as a round starts from the app
    private var foregroundKnown = false
    // The "all allowed apps" page instead of the countdown; goes back after [ALL_APPS_IDLE_MS] untouched
    private var showingAll = false
    private val backToCountdown = Runnable { showCountdown() }
    private var liftAll = false

    private val tick = object : Runnable {
        override fun run() {
            if (!active) return
            refresh()
            updateCountdown()
            // Nobody sees the cover with the screen off; tick slowly then to save battery
            val screenOn = context.getSystemService(android.os.PowerManager::class.java)?.isInteractive != false
            handler.postDelayed(this, if (screenOn) TICK_MS else SCREEN_OFF_TICK_MS)
        }
    }

    fun start() {
        if (active) return
        active = true
        foregroundKnown = false
        handler.post(tick)
    }

    fun stop() {
        active = false
        showingAll = false
        handler.removeCallbacksAndMessages(null)
        detach()
    }

    /**
     * Safe from any thread. [packageName] is the app in front; [lift] uncovers everything
     * (a break, or a strict-mode unlock of the app in front).
     */
    fun onForeground(packageName: String?, lift: Boolean) {
        handler.post {
            foreground = packageName
            foregroundKnown = true
            liftAll = lift
            refresh()
            updateCountdown() // may be stale after the slow screen-off ticks
        }
    }

    private fun enabled(): Boolean =
        AppSettings.prefs(context).getBoolean(AppSettings.KEY_OVERLAY_ENABLED, true)

    private fun allowedApps(): List<String> {
        val pm = context.packageManager
        return AppSettings.prefs(context).getStringSet(AppSettings.KEY_OVERLAY_APPS, emptySet()).orEmpty()
            .filter { it != context.packageName && AllowedApps.isAllowed(context, it) && pm.getLaunchIntentForPackage(it) != null }
            .sortedBy { label(it).lowercase() }
            .take(AppSettings.OVERLAY_MAX_APPS)
    }

    private fun shouldCover(): Boolean {
        if (!active || !enabled() || liftAll || !foregroundKnown) return false
        val now = SystemClock.elapsedRealtime()
        if (now < minimizedUntil || now - launchedAt < LAUNCH_GRACE_MS) return false
        val fg = foreground ?: return true
        // Lifted for any allowed app, not only those listed on it. Settings and the home
        // screen are usable during focus but stay covered: the cover is the home screen then
        return !usable(fg)
    }

    /** An app the cover lifts for: Tapodoro, calls, texts, the camera, alarms, and the user's allowed apps. */
    private fun usable(pkg: String): Boolean =
        pkg == context.packageName || pkg in ALWAYS_ALLOWED || pkg in NeverBlocked.alarmApps(context) ||
            pkg in AllowedApps.chosen(context)

    private fun refresh() {
        if (shouldCover()) attach() else detach()
    }

    private fun attach() {
        if (view != null || !Settings.canDrawOverlays(context)) return
        val cover = buildCover()
        try {
            windowManager.addView(cover, layoutParams())
            view = cover
            updateCountdown()
        } catch (e: Exception) {
            Log.w("SessionCover", "Could not show cover", e)
        }
    }

    private fun detach() {
        handler.removeCallbacks(backToCountdown)
        view?.let {
            try {
                windowManager.removeView(it)
            } catch (e: Exception) {
                Log.w("SessionCover", "Could not remove cover", e)
            }
        }
        view = null
        countdownView = null
        endsView = null
    }

    private fun minimize() {
        showingAll = false
        minimizedUntil = SystemClock.elapsedRealtime() + AppSettings.OVERLAY_REAPPEAR_MS
        detach()
    }

    private fun launch(intent: Intent?) {
        intent ?: return
        showingAll = false
        launchedAt = SystemClock.elapsedRealtime()
        detach()
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.w("SessionCover", "Could not launch ${intent.component}", e)
        }
    }

    private fun updateCountdown() {
        val countdown = countdownView ?: return
        val ends = endsView ?: return
        val endAt = sessionEndAt(context)
        if (endAt > 0) {
            val remaining = sessionTimeLeft(context)
            countdown.text = formatCountdown(remaining)
            countdown.contentDescription = spokenCountdown(context, remaining)
            ends.text = context.getString(R.string.status_ends_at_time, formatClockTime(context, endAt))
        } else {
            countdown.text = context.getString(R.string.cover_active)
            countdown.contentDescription = null
            ends.text = context.getString(R.string.cover_until_stopped)
        }
    }

    private fun buildCover(): View = if (showingAll) buildAllAppsPage() else buildCountdownPage()

    private fun buildCountdownPage(): View {
        val root = FrameLayout(context).apply { setBackgroundColor(COLOR_BG) }

        val minimize = text("–", 30f, COLOR_TEXT).apply {
            gravity = Gravity.CENTER
            contentDescription = context.getString(R.string.cover_minimize)
            setOnClickListener { minimize() }
        }
        root.addView(minimize, FrameLayout.LayoutParams(dp(56), dp(56), Gravity.TOP or Gravity.END).apply {
            topMargin = statusBarHeight() + dp(8)
            marginEnd = dp(12)
        })

        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), 0, dp(24), 0)
        }
        // App icon as the lock-screen badge
        column.addView(ImageView(context).apply {
            runCatching { setImageDrawable(context.packageManager.getApplicationIcon(context.packageName)) }
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(88), dp(88)).apply { bottomMargin = dp(16) })
        column.addView(text(context.getString(R.string.cover_focusing), 14f, COLOR_ACCENT).apply {
            letterSpacing = 0.15f
            typeface = Typeface.DEFAULT_BOLD
        })
        // As large as the screen width allows; auto-sizing needs a fixed height
        countdownView = text("", 160f, COLOR_TEXT).apply {
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            fontFeatureSettings = "tnum"
            maxLines = 1
            gravity = Gravity.CENTER
            TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                this, 48, 160, 2, TypedValue.COMPLEX_UNIT_SP
            )
        }
        column.addView(countdownView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(170)
        ))
        endsView = text("", 16f, COLOR_MUTED)
        column.addView(endsView)

        val apps = allowedApps()
        column.addView(space(dp(40)))
        if (apps.isEmpty()) {
            column.addView(text(context.getString(R.string.cover_no_allowed_apps), 14f, COLOR_MUTED).apply {
                gravity = Gravity.CENTER
            })
        } else {
            apps.chunked(4).forEach { rowApps ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_HORIZONTAL
                }
                rowApps.forEach { row.addView(appCell(it)) }
                column.addView(row)
            }
        }

        column.addView(space(dp(16)))
        column.addView(textButton(context.getString(R.string.cover_all_apps), COLOR_TEXT) { showAllApps() })
        column.addView(space(dp(8)))
        column.addView(textButton(context.getString(R.string.cover_open_tapodoro), COLOR_ACCENT) {
            launch(Intent(context, MainActivity::class.java))
        })
        return wrapScrolling(root, column)
    }

    /**
     * Every app that can be opened during focus: the listed ones, the other allowed apps, and
     * calls, messages, the camera and the clock. Goes back to the countdown on Back,
     * or after [ALL_APPS_IDLE_MS] without a touch.
     */
    private fun buildAllAppsPage(): View {
        // Any touch on the page restarts the wait before going back
        val root = object : FrameLayout(context) {
            override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
                handler.removeCallbacks(backToCountdown)
                handler.postDelayed(backToCountdown, ALL_APPS_IDLE_MS)
                return super.dispatchTouchEvent(ev)
            }
        }.apply { setBackgroundColor(COLOR_BG) }
        handler.removeCallbacks(backToCountdown)
        handler.postDelayed(backToCountdown, ALL_APPS_IDLE_MS)

        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), statusBarHeight() + dp(24), dp(16), dp(24))
        }
        column.addView(text(context.getString(R.string.cover_all_apps_title), 14f, COLOR_ACCENT).apply {
            letterSpacing = 0.15f
            typeface = Typeface.DEFAULT_BOLD
        })
        column.addView(space(dp(20)))
        allAllowedApps().chunked(4).forEach { rowApps ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_HORIZONTAL
            }
            rowApps.forEach { row.addView(appCell(it)) }
            column.addView(row)
        }
        column.addView(space(dp(24)))
        column.addView(textButton(context.getString(R.string.cover_back), COLOR_ACCENT) { showCountdown() })
        return wrapScrolling(root, column)
    }

    private fun showAllApps() {
        showingAll = true
        detach()
        refresh()
    }

    private fun showCountdown() {
        if (!showingAll) return
        showingAll = false
        detach()
        refresh()
    }

    /** Every app the cover lifts for that can be opened, the listed ones first, each once. */
    private fun allAllowedApps(): List<String> {
        val pm = context.packageManager
        val rest = (AllowedApps.chosen(context) + ALWAYS_ALLOWED + NeverBlocked.alarmApps(context))
            .filter { it != context.packageName && pm.getLaunchIntentForPackage(it) != null }
            .sortedBy { label(it).lowercase() }
        return (allowedApps() + rest).distinct()
    }

    // A tappable line of text, at least 48dp tall (WCAG 2.5.5 / Android accessibility guidance)
    private fun textButton(value: String, color: Int, onClick: () -> Unit) = text(value, 15f, color).apply {
        typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(16), dp(12), dp(16), dp(12))
        minHeight = dp(48)
        gravity = Gravity.CENTER
        setOnClickListener { onClick() }
    }

    private fun wrapScrolling(root: FrameLayout, column: LinearLayout): View {
        // Centred, but scrolls when large system fonts make it taller than the screen.
        // Added before the minimize button so that button stays on top and tappable.
        val scroller = ScrollView(context).apply { isFillViewport = true }
        val centerer = FrameLayout(context)
        centerer.addView(column, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ))
        scroller.addView(centerer, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ))
        root.addView(scroller, 0, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        return root
    }

    private fun appCell(pkg: String): View {
        val pm = context.packageManager
        val cell = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(4), dp(8), dp(4), dp(8))
            contentDescription = label(pkg)
            setOnClickListener { launch(pm.getLaunchIntentForPackage(pkg)) }
        }
        cell.addView(ImageView(context).apply {
            runCatching { setImageDrawable(pm.getApplicationIcon(pkg)) }
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(56), dp(56)))
        cell.addView(text(label(pkg), 12f, COLOR_TEXT).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(72), LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
        return cell
    }

    private fun label(pkg: String): String = runCatching {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    // Vertical LinearLayout children default to full width, so center the text itself
    private fun text(value: String, sizeSp: Float, color: Int) = TextView(context).apply {
        text = value
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        gravity = Gravity.CENTER_HORIZONTAL
    }

    private fun space(height: Int) = View(context).apply {
        layoutParams = LinearLayout.LayoutParams(1, height)
    }

    private fun layoutParams(): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            // Not focusable so the keyboard isn't captured; full size so it takes every touch.
            // NO_LIMITS lets the background run behind the transparent status and nav bars
            // KEEP_SCREEN_ON stops the display timing out while the cover is showing
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun statusBarHeight(): Int {
        val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) context.resources.getDimensionPixelSize(id) else dp(24)
    }

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
