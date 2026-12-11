package com.example.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.local.AppDatabase
import com.example.data.local.ScheduleEntity
import com.example.data.model.ScheduleEncoding

class AlarmScheduler(private val context: Context) {

    private val alarmManager: AlarmManager
        get() = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private val db: AppDatabase
        get() = AppDatabase.getInstance(context)

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    suspend fun resyncAllAlarms() {
        val schedules = db.scheduleDao().getAllSchedulesOnce()
        for (item in schedules) {
            val sched = item.schedule
            if (sched.isEnabled && sched.tapFlowId != null) {
                scheduleNextFor(sched)
            } else {
                cancelScheduleAlarm(sched.id)
                db.scheduleDao().updateNextTriggerAt(sched.id, null)
            }
        }
    }

    suspend fun scheduleNextFor(schedule: ScheduleEntity): Long? {
        if (!schedule.isEnabled || schedule.tapFlowId == null) {
            cancelScheduleAlarm(schedule.id)
            db.scheduleDao().updateNextTriggerAt(schedule.id, null)
            return null
        }

        val ranges = ScheduleEncoding.parseTimeRanges(schedule.timeRangesCsv)
        val days = ScheduleEncoding.parseDays(schedule.daysCsv)
        val nextTrigger = ScheduleCalculator.computeNextTriggerMillis(
            ranges = ranges,
            daysOfWeek = days
        )

        if (nextTrigger == null) {
            cancelScheduleAlarm(schedule.id)
            db.scheduleDao().updateNextTriggerAt(schedule.id, null)
            return null
        }

        val pendingIntent = buildPendingIntent(schedule.id)
        try {
            if (canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    nextTrigger,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    nextTrigger,
                    pendingIntent
                )
            }
        } catch (_: SecurityException) {
            runCatching {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    nextTrigger,
                    pendingIntent
                )
            }
        }

        db.scheduleDao().updateNextTriggerAt(schedule.id, nextTrigger)
        return nextTrigger
    }

    fun cancelScheduleAlarm(scheduleId: Long) {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_TRIGGER_SCHEDULE
        }
        val existing = PendingIntent.getBroadcast(
            context,
            requestCodeFor(scheduleId),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null) {
            alarmManager.cancel(existing)
            existing.cancel()
        }
    }

    private fun buildPendingIntent(scheduleId: Long): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_TRIGGER_SCHEDULE
            putExtra(EXTRA_SCHEDULE_ID, scheduleId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCodeFor(scheduleId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun requestCodeFor(scheduleId: Long): Int {
        return (scheduleId and 0x7FFFFFFFL).toInt()
    }

    companion object {
        const val ACTION_TRIGGER_SCHEDULE = "com.example.action.TRIGGER_SCHEDULE"
        const val EXTRA_SCHEDULE_ID = "extra_schedule_id"
    }
}
