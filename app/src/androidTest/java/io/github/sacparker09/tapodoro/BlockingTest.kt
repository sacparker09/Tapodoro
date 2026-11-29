package io.github.sacparker09.tapodoro

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Blocked apps get the block screen during a round; clock apps (alarms) never do. */
@RunWith(AndroidJUnit4::class)
class BlockingTest {

    private val context get() = TestDevice.context

    @Before
    fun setUp() = TestDevice.prepare()

    @After
    fun tearDown() = TestDevice.reset()

    @Test
    fun blockedAppGetsTheBlockScreen() {
        val settings = "com.android.settings"
        TestDevice.block(settings)
        startRound()

        context.startActivity(
            Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )

        assertTrue(
            "no block screen; in front: ${TestDevice.topActivity()}",
            TestDevice.waitUntil(8_000) { TestDevice.topActivity() == "${TestDevice.pkg}/.BlockingActivity" }
        )
    }

    @Test
    fun clockAppIsNeverBlocked() {
        val clock = NeverBlocked.CLOCK_APPS.firstOrNull { context.packageManager.getLaunchIntentForPackage(it) != null }
        assumeTrue("no clock app on this device", clock != null)
        TestDevice.block(clock!!)
        startRound()

        context.startActivity(
            context.packageManager.getLaunchIntentForPackage(clock)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )

        assertTrue("clock didn't open", TestDevice.waitUntil(8_000) { TestDevice.topPackage() == clock })
        // Several of the service's once-a-second checks
        TestDevice.holdsFor(5_000) { TestDevice.topPackage() == clock }
        assertEquals("the clock app was blocked", clock, TestDevice.topPackage())
    }

    private fun startRound() {
        startTimedSession(context, 25)
        assertTrue("service didn't start", TestDevice.waitUntil(5_000) { AppMonitoringService.isRunning })
    }
}
