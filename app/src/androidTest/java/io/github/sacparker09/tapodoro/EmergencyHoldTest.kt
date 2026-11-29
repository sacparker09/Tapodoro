package io.github.sacparker09.tapodoro

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.cos
import kotlin.math.sin

/**
 * The emergency hold on the main screen stops a round after a full hold, even while the
 * finger slides around, and a shorter hold doesn't. Real time and real touch events, since
 * the bug it guards against was in how a moving finger was tracked.
 */
@RunWith(AndroidJUnit4::class)
class EmergencyHoldTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)

    @Before
    fun setUp() {
        TestDevice.prepare()
        startTimedSession(TestDevice.context, 25)
        assertTrue("service didn't start", TestDevice.waitUntil(5_000) { AppMonitoringService.isRunning })
        ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun tearDown() = TestDevice.reset()

    @Test
    fun fullHoldWithAMovingFingerStopsTheRound() {
        holdButton(holdMs = (AppSettings.DEFAULT_OVERRIDE_SECONDS + 2) * 1000L)
        assertTrue(
            "round still running after a full hold",
            TestDevice.waitUntil(5_000) { !AppMonitoringService.isRunning }
        )
    }

    @Test
    fun shortHoldLeavesTheRoundRunning() {
        holdButton(holdMs = 3_000)
        SystemClock.sleep(1_000)
        assertTrue("a short hold stopped the round", AppMonitoringService.isRunning)
    }

    @Test
    fun screenReaderActivationStartsTheTimedHold() {
        // What TalkBack's double-tap (or Voice Access) sends: an accessibility click, no touch
        val prefix = TestDevice.context.getString(R.string.main_hold_a11y_force_stop).substringBefore("%").trim()
        assertNotNull(device.wait(Until.findObject(By.descStartsWith(prefix)), 10_000))
        fun find(n: android.view.accessibility.AccessibilityNodeInfo?): android.view.accessibility.AccessibilityNodeInfo? {
            n ?: return null
            if (n.isClickable && n.contentDescription?.startsWith(prefix) == true) return n
            return (0 until n.childCount).firstNotNullOfOrNull { find(n.getChild(it)) }
        }
        val node = find(instrumentation.uiAutomation.rootInActiveWindow)
        assertNotNull("hold button not clickable for screen readers", node)
        assertTrue(node!!.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK))

        SystemClock.sleep(3_000)
        assertTrue("stopped before the hold time", AppMonitoringService.isRunning)
        assertTrue(
            "round still running after the hold time",
            TestDevice.waitUntil((AppSettings.DEFAULT_OVERRIDE_SECONDS + 5) * 1000L) { !AppMonitoringService.isRunning }
        )
    }

    /** Presses the hold button, circles the finger (well past its edges), then lifts. */
    private fun holdButton(holdMs: Long) {
        // Found by what a screen reader says for it ("Emergency override. Hold for …"), in the device's language
        val prefix = TestDevice.context.getString(R.string.main_hold_a11y_force_stop).substringBefore("%").trim()
        val button = device.wait(Until.findObject(By.descStartsWith(prefix)), 10_000)
        assertNotNull("no hold button on the main screen", button)
        val bounds = button.visibleBounds
        val x0 = bounds.exactCenterX()
        val y0 = bounds.exactCenterY()

        val downAt = SystemClock.uptimeMillis()
        inject(downAt, MotionEvent.ACTION_DOWN, x0, y0)
        var x = x0
        var y = y0
        var step = 0
        while (SystemClock.uptimeMillis() - downAt < holdMs) {
            SystemClock.sleep(100)
            // A wandering circle up to 200 px out, so the finger leaves the button
            val angle = step * 0.3
            val radius = (step * 4f).coerceAtMost(200f)
            x = x0 + (radius * cos(angle)).toFloat()
            y = y0 + (radius * sin(angle)).toFloat()
            inject(downAt, MotionEvent.ACTION_MOVE, x, y)
            step++
        }
        inject(downAt, MotionEvent.ACTION_UP, x, y)
        assertFalse("hold took far longer than asked", SystemClock.uptimeMillis() - downAt > holdMs + 5_000)
    }

    private fun inject(downAt: Long, action: Int, x: Float, y: Float) {
        val event = MotionEvent.obtain(downAt, SystemClock.uptimeMillis(), action, x, y, 0).apply {
            source = InputDevice.SOURCE_TOUCHSCREEN
        }
        instrumentation.uiAutomation.injectInputEvent(event, true)
        event.recycle()
    }
}
