package com.example.data.model

enum class StepType {
    TAP,
    WAIT,
    SWIPE,
    OPEN_APP,
    CLICK_BY_TEXT,
    CHECKER
}

enum class ExecutionResult {
    SUCCESS,
    STOPPED,
    FAILED
}

data class TimeOfDay(
    val hour: Int,
    val minute: Int
) : Comparable<TimeOfDay> {
    val totalMinutes: Int get() = hour * 60 + minute

    override fun compareTo(other: TimeOfDay): Int {
        return totalMinutes.compareTo(other.totalMinutes)
    }

    fun format24h(): String = "%02d:%02d".format(hour.coerceIn(0, 23), minute.coerceIn(0, 59))

    companion object {
        fun parseOrNull(raw: String): TimeOfDay? {
            val parts = raw.trim().split(":")
            if (parts.size != 2) return null
            val h = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            if (h !in 0..23 || m !in 0..59) return null
            return TimeOfDay(h, m)
        }
    }
}

data class TimeRange(
    val start: TimeOfDay,
    val end: TimeOfDay
) : Comparable<TimeRange> {
    override fun compareTo(other: TimeRange): Int {
        val cmp = start.compareTo(other.start)
        return if (cmp != 0) cmp else end.compareTo(other.end)
    }

    fun formatDisplay(): String =
        if (start == end) start.format24h() else "${start.format24h()} – ${end.format24h()}"

    fun formatEncoded(): String = "${start.format24h()}-${end.format24h()}"

    companion object {
        fun parseOrNull(raw: String): TimeRange? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            val parts = trimmed.split("-")
            return when (parts.size) {
                1 -> TimeOfDay.parseOrNull(parts[0])?.let { TimeRange(it, it) }
                2 -> {
                    val s = TimeOfDay.parseOrNull(parts[0]) ?: return null
                    val e = TimeOfDay.parseOrNull(parts[1]) ?: return null
                    if (e < s) null else TimeRange(s, e)
                }
                else -> null
            }
        }
    }
}

object ScheduleEncoding {
    // ISO day-of-week: 1 = Mon .. 7 = Sun
    val ALL_DAYS = listOf(1, 2, 3, 4, 5, 6, 7)

    fun dayShortLabel(isoDay: Int): String = when (isoDay) {
        1 -> "Mon"
        2 -> "Tue"
        3 -> "Wed"
        4 -> "Thu"
        5 -> "Fri"
        6 -> "Sat"
        7 -> "Sun"
        else -> "?"
    }

    fun formatDaysSummary(days: Set<Int>): String = when {
        days.size == 7 -> "Every day"
        days == setOf(1, 2, 3, 4, 5) -> "Mon–Fri"
        days == setOf(6, 7) -> "Sat–Sun"
        days.isEmpty() -> "No days"
        else -> days.sorted().joinToString(", ") { dayShortLabel(it) }
    }

    fun parseTimeRanges(csv: String): List<TimeRange> =
        csv.split(",")
            .mapNotNull { TimeRange.parseOrNull(it) }
            .distinct()
            .sorted()

    fun encodeTimeRanges(ranges: List<TimeRange>): String =
        ranges.distinct().sorted().joinToString(",") { it.formatEncoded() }

    fun parseDays(csv: String): Set<Int> =
        csv.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..7 }
            .toSet()

    fun encodeDays(days: Set<Int>): String =
        days.filter { it in 1..7 }.sorted().joinToString(",")
}
