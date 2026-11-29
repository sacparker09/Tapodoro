package io.github.sacparker09.tapodoro

import android.app.AlarmManager
import android.content.Context

/**
 * Apps a session never blocks or covers, whatever the blocked list says: an alarm or timer
 * ringing during a round has to be seen and stopped.
 */
object NeverBlocked {

    /** Clock apps across major OEMs; their alarm and timer screens ring through them. */
    val CLOCK_APPS = setOf(
        "com.google.android.deskclock",
        "com.android.deskclock",
        "com.sec.android.app.clockpackage",
        "com.oneplus.deskclock",
        "com.coloros.alarmclock",
        "com.oplus.alarmclock",
        "com.android.alarmclock",
        "com.miui.clock",
        "com.huawei.deskclock",
        "com.motorola.timeweatherwidget",
        "com.sonyericsson.organizer",
        "com.asus.deskclock",
        "com.lge.clock"
    )

    /** Clock apps plus whichever app set the next alarm (a third-party alarm app). */
    fun alarmApps(context: Context): Set<String> {
        val nextAlarmApp = runCatching {
            context.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.showIntent?.creatorPackage
        }.getOrNull()
        return if (nextAlarmApp != null && nextAlarmApp != context.packageName) CLOCK_APPS + nextAlarmApp else CLOCK_APPS
    }
}
