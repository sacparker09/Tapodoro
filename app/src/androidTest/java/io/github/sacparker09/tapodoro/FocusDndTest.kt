package io.github.sacparker09.tapodoro

import android.app.NotificationManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** "Do Not Disturb during rounds" turns DND on for a round and off after, and leaves the user's own DND alone. */
@RunWith(AndroidJUnit4::class)
class FocusDndTest {

    private val context get() = TestDevice.context
    private val nm get() = context.getSystemService(NotificationManager::class.java)
    private var hadAccess = false

    @Before
    fun setUp() {
        TestDevice.prepare()
        hadAccess = nm.isNotificationPolicyAccessGranted
        TestDevice.shell("cmd notification allow_dnd ${TestDevice.pkg}")
        assertTrue("couldn't get Do Not Disturb access", TestDevice.waitUntil(3_000) { nm.isNotificationPolicyAccessGranted })
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        AppSettings.prefs(context).edit().putBoolean(AppSettings.KEY_DND_DURING_ROUNDS, true).commit()
    }

    @After
    fun tearDown() {
        TestDevice.reset()
        AppSettings.prefs(context).edit().putBoolean(AppSettings.KEY_DND_DURING_ROUNDS, false).commit()
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        if (!hadAccess) TestDevice.shell("cmd notification disallow_dnd ${TestDevice.pkg}")
    }

    @Test
    fun onDuringTheRoundAndOffAfter() {
        startTimedSession(context, 25)
        assertTrue(
            "DND didn't turn on for the round",
            TestDevice.waitUntil(5_000) { nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_PRIORITY }
        )

        stopMonitoringSession(context)
        assertTrue(
            "DND didn't turn off after the round",
            TestDevice.waitUntil(5_000) { nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL }
        )
    }

    @Test
    fun leavesDndAloneWhenItWasAlreadyOn() {
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        startTimedSession(context, 25)
        assertTrue(TestDevice.waitUntil(5_000) { AppMonitoringService.isRunning })
        assertFalse(
            "Tapodoro took over DND that was already on",
            AppSettings.prefs(context).contains(FocusDnd.KEY_PREVIOUS_FILTER)
        )

        stopMonitoringSession(context)
        TestDevice.waitUntil(5_000) { !AppMonitoringService.isRunning }
        assertEquals(
            "Tapodoro turned off DND it didn't turn on",
            NotificationManager.INTERRUPTION_FILTER_PRIORITY,
            nm.currentInterruptionFilter
        )
    }
}
