package io.github.sacparker09.tapodoro

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** A round whose time ran out while Tapodoro wasn't running still counts on reopening. */
@RunWith(AndroidJUnit4::class)
class SessionLifecycleTest {

    @Before
    fun setUp() = TestDevice.prepare()

    @After
    fun tearDown() = TestDevice.reset()

    @Test
    fun roundThatExpiredWhileClosedIsCountedOnReopen() {
        val context = TestDevice.context
        val roundsBefore = FocusStats.today(context).rounds
        val now = System.currentTimeMillis()
        // As if Android killed Tapodoro mid-round and the round's time ran out meanwhile
        AppSettings.prefs(context).edit()
            .putBoolean(AppSettings.KEY_MONITORING_ACTIVE, true)
            .putLong(AppSettings.KEY_SESSION_STARTED_AT, now - 26 * 60_000L)
            .putLong(AppSettings.KEY_SESSION_END_AT, now - 60_000L)
            .putInt(AppSettings.KEY_LAST_SESSION_MINUTES, 25)
            .commit()

        ActivityScenario.launch(MainActivity::class.java)

        assertTrue(
            "the expired round wasn't counted",
            TestDevice.waitUntil(10_000) { FocusStats.today(context).rounds == roundsBefore + 1 }
        )
        // Counted once only
        TestDevice.holdsFor(2_000) { true }
        assertEquals(roundsBefore + 1, FocusStats.today(context).rounds)
    }
}
