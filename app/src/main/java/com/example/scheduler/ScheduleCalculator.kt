package com.example.scheduler

import com.example.data.model.TimeRange
import java.util.Calendar
import java.util.TimeZone
import kotlin.random.Random

object ScheduleCalculator {

    /**
     * Computes the next trigger timestamp in UTC millis by finding the next matching
     * [daysOfWeek] (1=Mon..7=Sun) and [TimeRange], then picking a random timestamp
     * inside [range.start, range.end].
     */
    fun computeNextTriggerMillis(
        ranges: List<TimeRange>,
        daysOfWeek: Set<Int>,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
        randomOffsetSecondsOverride: Int? = null
    ): Long? {
        if (ranges.isEmpty() || daysOfWeek.isEmpty()) return null
        val sortedRanges = ranges.distinct().sorted()

        val baseCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        for (dayOffset in 0..7) {
            val candidateDay = (baseCal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, dayOffset)
            }
            val isoDay = calendarDayToIso(candidateDay.get(Calendar.DAY_OF_WEEK))
            if (isoDay !in daysOfWeek) continue

            for (range in sortedRanges) {
                val startCal = (candidateDay.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, range.start.hour)
                    set(Calendar.MINUTE, range.start.minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val endCal = (candidateDay.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, range.end.hour)
                    set(Calendar.MINUTE, range.end.minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val startMillis = startCal.timeInMillis
                val endMillis = endCal.timeInMillis.coerceAtLeast(startMillis)

                if (startMillis > nowMillis + 1_000L) {
                    val spanSeconds = ((endMillis - startMillis) / 1_000L).toInt().coerceAtLeast(0)
                    val offsetSeconds = if (randomOffsetSecondsOverride != null) {
                        randomOffsetSecondsOverride.coerceIn(0, spanSeconds)
                    } else if (spanSeconds > 0) {
                        Random.nextInt(0, spanSeconds + 1)
                    } else {
                        0
                    }
                    return startMillis + offsetSeconds * 1_000L
                }
            }
        }
        return null
    }

    fun calendarDayToIso(calendarDayOfWeek: Int): Int = when (calendarDayOfWeek) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        Calendar.SUNDAY -> 7
        else -> 1
    }
}
