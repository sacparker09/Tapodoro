package io.github.sacparker09.tapodoro

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryTipTest {
    @Test
    fun brandsThatPutAppsToSleepGetTheTip() {
        listOf("samsung", "Samsung", "Xiaomi", "OnePlus", " HUAWEI ").forEach {
            assertTrue(it, BatteryTip.brandPutsAppsToSleep(it))
        }
    }

    @Test
    fun otherBrandsDont() {
        listOf("Google", "motorola", "Nothing", "Fairphone", "").forEach {
            assertFalse(it, BatteryTip.brandPutsAppsToSleep(it))
        }
    }
}
