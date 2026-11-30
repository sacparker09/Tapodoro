package io.github.sacparker09.tapodoro

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Once a round ends, apps that were blocked during it open normally again. */
@RunWith(AndroidJUnit4::class)
class BlockScreenAfterRoundTest {

    private val context get() = TestDevice.context
    private val settings = "com.android.settings"

    @Before
    fun setUp() {
        TestDevice.saveUserState()
        TestDevice.prepare()
    }

    @After
    fun tearDown() {
        TestDevice.reset()
        TestDevice.restoreUserState()
    }

    @Test
    fun appLeftViaHomeOpensAfterTheRound() {
        blockSettingsAndOpenIt()
        TestDevice.shell("input keyevent KEYCODE_HOME")
        endRoundAndReopenSettings()
    }

    @Test
    fun appStillOnTheBlockScreenOpensAfterTheRound() {
        blockSettingsAndOpenIt()
        endRoundAndReopenSettings()
    }

    @Test
    fun withTheCoverOnAppOpensAfterTheRound() {
        AppSettings.prefs(context).edit().putBoolean(AppSettings.KEY_OVERLAY_ENABLED, true).commit()
        blockSettingsAndOpenIt()
        TestDevice.shell("input keyevent KEYCODE_HOME")
        endRoundAndReopenSettings()
    }

    private fun blockSettingsAndOpenIt() {
        TestDevice.block(settings)
        startTimedSession(context, 25)
        assertTrue("service didn't start", TestDevice.waitUntil(5_000) { AppMonitoringService.isRunning })
        openSettings()
        assertTrue(
            "no block screen; in front: ${TestDevice.topActivity()}",
            TestDevice.waitUntil(8_000) { TestDevice.topActivity() == "${TestDevice.pkg}/.BlockingActivity" }
        )
    }

    private fun endRoundAndReopenSettings() {
        // The service notices the end on its next once-a-second check
        AppSettings.prefs(context).edit()
            .putLong(AppSettings.KEY_SESSION_END_AT, System.currentTimeMillis() - 1)
            .commit()
        assertTrue("round didn't end", TestDevice.waitUntil(8_000) { !AppMonitoringService.isRunning })
        // Past the "focus time is over" screen
        TestDevice.waitUntil(3_000) { TestDevice.topActivity()?.endsWith(".SessionEndActivity") == true }
        TestDevice.shell("input keyevent KEYCODE_HOME")
        TestDevice.waitUntil(3_000) { TestDevice.topPackage() != TestDevice.pkg }

        openSettings()
        assertTrue(
            "Settings didn't open after the round; in front: ${TestDevice.topActivity()}",
            TestDevice.waitUntil(5_000) { TestDevice.topPackage() == settings }
        )
        assertTrue(
            "block screen came back after the round; in front: ${TestDevice.topActivity()}",
            TestDevice.holdsFor(3_000) { TestDevice.topPackage() == settings }
        )
    }

    // As the launcher opens it: brings back the existing task rather than starting fresh
    private fun openSettings() = context.startActivity(
        context.packageManager.getLaunchIntentForPackage(settings)!!
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
    )
}
