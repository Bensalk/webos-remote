package com.bensalk.lgremote.extras

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.bensalk.lgremote.data.AutomationStore
import com.bensalk.lgremote.data.Schedule
import com.bensalk.lgremote.tv.TvManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar

/** Sets phone alarms for the scheduled actions. */
object Scheduler {

    private const val EXTRA_ID = "schedule_id"

    fun canBeExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        return context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    }

    fun rescheduleAll(context: Context) {
        val store = AutomationStore(context)
        store.schedules().forEach { schedule(context, it) }
    }

    fun cancel(context: Context, id: String) {
        context.getSystemService(AlarmManager::class.java).cancel(pending(context, id))
    }

    fun schedule(context: Context, s: Schedule) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = pending(context, s.id)
        am.cancel(pi)
        if (!s.enabled) return
        val at = nextTime(s) ?: return
        if (canBeExact(context)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun pending(context: Context, id: String): PendingIntent {
        val intent = Intent(context, ScheduleReceiver::class.java)
            .setAction("com.bensalk.lgremote.SCHEDULE.$id")
            .putExtra(EXTRA_ID, id)
        return PendingIntent.getBroadcast(
            context, id.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun nextTime(s: Schedule): Long? {
        val now = System.currentTimeMillis()
        for (d in 0..7) {
            val cal = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, d)
                set(Calendar.HOUR_OF_DAY, s.hour)
                set(Calendar.MINUTE, s.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (cal.timeInMillis > now && (s.days.isEmpty() || cal.get(Calendar.DAY_OF_WEEK) in s.days)) {
                return cal.timeInMillis
            }
        }
        return null
    }

    internal fun idFrom(intent: Intent): String? = intent.getStringExtra(EXTRA_ID)
}

/** Runs a scheduled action when its alarm goes off, then sets the next alarm. */
class ScheduleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val id = Scheduler.idFrom(intent) ?: return
        TvManager.init(context)
        val store = AutomationStore(context)
        val schedule = store.schedules().firstOrNull { it.id == id } ?: return
        val result = goAsync()
        scope.launch {
            try {
                withTimeoutOrNull(9_000) {
                    when (schedule.action) {
                        "off" -> TvManager.scheduledPowerOff()
                        "on" -> TvManager.scheduledPowerOn()
                        "scene" -> store.scenes().firstOrNull { it.id == schedule.sceneId }
                            ?.let { TvManager.runScene(it) }
                    }
                }
            } finally {
                Scheduler.schedule(context, schedule)
                result.finish()
            }
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}

/** Sets the alarms again after the phone restarts or the app is updated. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Scheduler.rescheduleAll(context)
    }
}
