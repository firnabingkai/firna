package com.example.scheduler

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.example.data.local.AppDatabase
import com.example.service.ExecutionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = powerManager?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "AUTOPOS::AlarmTriggerWakeLock"
        )?.apply {
            acquire(20_000L)
        }

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val scheduler = AlarmScheduler(appContext)
                when (intent.action) {
                    AlarmScheduler.ACTION_TRIGGER_SCHEDULE -> {
                        val scheduleId = intent.getLongExtra(AlarmScheduler.EXTRA_SCHEDULE_ID, -1L)
                        val db = AppDatabase.getInstance(appContext)
                        val details = if (scheduleId > 0L) {
                            db.scheduleDao().getScheduleWithDetails(scheduleId)
                        } else null

                        if (details != null && details.schedule.isEnabled) {
                            ExecutionManager.getInstance(appContext)
                                .runSchedule(details, triggerSource = "Scheduled")
                            scheduler.scheduleNextFor(details.schedule)
                        } else if (details != null) {
                            db.scheduleDao().updateNextTriggerAt(details.schedule.id, null)
                        }
                    }

                    Intent.ACTION_BOOT_COMPLETED,
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED,
                    AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                        scheduler.resyncAllAlarms()
                    }
                }
            } finally {
                if (wakeLock?.isHeld == true) {
                    runCatching { wakeLock.release() }
                }
                pendingResult.finish()
            }
        }
    }
}
