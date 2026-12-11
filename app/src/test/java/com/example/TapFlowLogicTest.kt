package com.example

import com.example.data.export.TapFlowJsonSerializer
import com.example.data.local.ExecutionLogEntity
import com.example.data.local.StepEntity
import com.example.data.local.TapFlowEntity
import com.example.data.local.TapFlowWithSteps
import com.example.data.model.ExecutionResult
import com.example.data.model.FailureStreakEvaluator
import com.example.data.model.ScheduleEncoding
import com.example.data.model.StepType
import com.example.data.model.TimeOfDay
import com.example.data.model.TimeRange
import com.example.scheduler.ScheduleCalculator
import com.example.telegram.TelegramFormatter
import com.example.telegram.TelegramSettings
import com.example.telegram.TelegramSettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.util.Calendar
import java.util.TimeZone

class TapFlowLogicTest {

    @Test
    fun `schedule calculator picks random time inside start and end time range`() {
        val tz = TimeZone.getTimeZone("UTC")
        val now = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 10, 8, 15, 0) // Thursday (ISO 4)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val trigger = ScheduleCalculator.computeNextTriggerMillis(
            ranges = listOf(
                TimeRange(TimeOfDay(8, 0), TimeOfDay(8, 10)),
                TimeRange(TimeOfDay(14, 0), TimeOfDay(14, 30))
            ),
            daysOfWeek = setOf(4),
            nowMillis = now,
            timeZone = tz,
            randomOffsetSecondsOverride = 600 // +10 min inside 14:00..14:30
        )

        assertNotNull(trigger)
        val expected = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 10, 14, 10, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(expected, trigger)
    }

    @Test
    fun `schedule calculator wraps to next matching day of week`() {
        val tz = TimeZone.getTimeZone("UTC")
        val now = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 10, 22, 0, 0) // Thursday
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val trigger = ScheduleCalculator.computeNextTriggerMillis(
            ranges = listOf(TimeRange(TimeOfDay(9, 0), TimeOfDay(9, 20))),
            daysOfWeek = setOf(1), // Monday
            nowMillis = now,
            timeZone = tz,
            randomOffsetSecondsOverride = 300
        )

        val expected = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 14, 9, 5, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(expected, trigger)
    }

    @Test
    fun `schedule calculator returns null when days or ranges are empty`() {
        assertNull(
            ScheduleCalculator.computeNextTriggerMillis(
                ranges = emptyList(),
                daysOfWeek = setOf(1)
            )
        )
        assertNull(
            ScheduleCalculator.computeNextTriggerMillis(
                ranges = listOf(TimeRange(TimeOfDay(9, 0), TimeOfDay(9, 15))),
                daysOfWeek = emptySet()
            )
        )
    }

    @Test
    fun `time range encoding and parsing roundtrips cleanly`() {
        val encoded = ScheduleEncoding.encodeTimeRanges(
            listOf(
                TimeRange(TimeOfDay(19, 0), TimeOfDay(19, 30)),
                TimeRange(TimeOfDay(8, 15), TimeOfDay(8, 45))
            )
        )
        assertEquals("08:15-08:45,19:00-19:30", encoded)
        val parsed = ScheduleEncoding.parseTimeRanges(encoded)
        assertEquals(2, parsed.size)
        assertEquals(TimeOfDay(8, 15), parsed[0].start)
        assertEquals(TimeOfDay(8, 45), parsed[0].end)
    }

    @Test
    fun `tap flow json export and import roundtrips workflow steps`() {
        val flow = TapFlowWithSteps(
            tapFlow = TapFlowEntity(id = 7L, name = "Daily Check-in"),
            steps = listOf(
                StepEntity(id = 1L, tapFlowId = 7L, sortOrder = 0, title = "Launch POS", type = StepType.OPEN_APP, packageName = "com.demo.app"),
                StepEntity(id = 2L, tapFlowId = 7L, sortOrder = 1, title = "Claim Daily Bonus", type = StepType.CLICK_BY_TEXT, textQuery = "Claim Bonus", exactMatch = true),
                StepEntity(id = 3L, tapFlowId = 7L, sortOrder = 2, title = "Confirm Tap", type = StepType.TAP, x1 = 540, y1 = 1280),
                StepEntity(id = 4L, tapFlowId = 7L, sortOrder = 3, title = "Wait Sync", type = StepType.WAIT, durationMs = 1200L),
                StepEntity(id = 5L, tapFlowId = 7L, sortOrder = 4, title = "Scroll Down", type = StepType.SWIPE, x1 = 500, y1 = 1600, x2 = 500, y2 = 400, durationMs = 350L)
            )
        )

        val json = TapFlowJsonSerializer.exportTapFlows(listOf(flow))
        assertTrue(json.contains("Daily Check-in"))
        assertTrue(json.contains("CLICK_BY_TEXT"))
        assertTrue(json.contains("Claim Daily Bonus"))

        val imported = TapFlowJsonSerializer.importTapFlows(json)
        assertEquals(1, imported.size)
        val graph = imported.first()
        assertEquals("Daily Check-in", graph.tapFlow.name)
        assertEquals(5, graph.steps.size)
        assertEquals("Launch POS", graph.steps[0].title)
        assertEquals(StepType.CLICK_BY_TEXT, graph.steps[1].type)
        assertEquals("Claim Bonus", graph.steps[1].textQuery)
        assertTrue(graph.steps[1].exactMatch)
        assertEquals(1200L, graph.steps[3].durationMs)
    }

    @Test
    fun `checker step type serializes and deserializes cleanly`() {
        val flow = TapFlowWithSteps(
            tapFlow = TapFlowEntity(id = 9L, name = "Safe Checkout"),
            steps = listOf(
                StepEntity(
                    id = 1L,
                    tapFlowId = 9L,
                    sortOrder = 0,
                    title = "Verify Checkout",
                    type = StepType.CHECKER,
                    textQuery = "Checkout",
                    exactMatch = true
                )
            )
        )
        val json = TapFlowJsonSerializer.exportTapFlows(listOf(flow))
        assertTrue(json.contains("CHECKER"))
        val imported = TapFlowJsonSerializer.importTapFlows(json).first()
        assertEquals(1, imported.steps.size)
        assertEquals(StepType.CHECKER, imported.steps[0].type)
        assertEquals("Checkout", imported.steps[0].textQuery)
        assertTrue(imported.steps[0].exactMatch)
    }

    @Test
    fun `failure streak evaluator triggers only on 3 consecutive failures after last auto disable`() {
        fun log(id: Long, result: ExecutionResult) = ExecutionLogEntity(
            id = id,
            scheduleId = 1L,
            profileName = "Test",
            triggerSource = "Scheduled",
            startedAtMillis = id * 1000L,
            finishedAtMillis = id * 1000L + 100L,
            result = result,
            message = result.name
        )

        // 2 failures -> false
        assertFalse(
            FailureStreakEvaluator.shouldAutoDisableAllSchedules(
                recentLogsNewestFirst = listOf(log(2, ExecutionResult.FAILED), log(1, ExecutionResult.FAILED)),
                lastAutoDisableLogId = 0L
            )
        )

        // 2 failures interrupted by SUCCESS -> false
        assertFalse(
            FailureStreakEvaluator.shouldAutoDisableAllSchedules(
                recentLogsNewestFirst = listOf(
                    log(4, ExecutionResult.FAILED),
                    log(3, ExecutionResult.FAILED),
                    log(2, ExecutionResult.SUCCESS),
                    log(1, ExecutionResult.FAILED)
                ),
                lastAutoDisableLogId = 0L
            )
        )

        // 3 consecutive failures -> true
        assertTrue(
            FailureStreakEvaluator.shouldAutoDisableAllSchedules(
                recentLogsNewestFirst = listOf(
                    log(5, ExecutionResult.FAILED),
                    log(4, ExecutionResult.FAILED),
                    log(3, ExecutionResult.FAILED),
                    log(2, ExecutionResult.SUCCESS)
                ),
                lastAutoDisableLogId = 0L
            )
        )

        // Already auto-disabled at id 5 -> 1 new failure at id 6 should NOT re-trigger
        assertFalse(
            FailureStreakEvaluator.shouldAutoDisableAllSchedules(
                recentLogsNewestFirst = listOf(
                    log(6, ExecutionResult.FAILED),
                    log(5, ExecutionResult.FAILED),
                    log(4, ExecutionResult.FAILED),
                    log(3, ExecutionResult.FAILED)
                ),
                lastAutoDisableLogId = 5L
            )
        )

        // Custom threshold = 5: 4 failures -> false, 5 failures -> true
        val fourFailures = (4L downTo 1L).map { log(it, ExecutionResult.FAILED) }
        val fiveFailures = (5L downTo 1L).map { log(it, ExecutionResult.FAILED) }
        assertFalse(
            FailureStreakEvaluator.shouldAutoDisableAllSchedules(
                recentLogsNewestFirst = fourFailures,
                lastAutoDisableLogId = 0L,
                threshold = 5,
                enabled = true
            )
        )
        assertTrue(
            FailureStreakEvaluator.shouldAutoDisableAllSchedules(
                recentLogsNewestFirst = fiveFailures,
                lastAutoDisableLogId = 0L,
                threshold = 5,
                enabled = true
            )
        )

        // When auto-disable is turned OFF, even 5 consecutive failures should NOT disable schedules
        assertFalse(
            FailureStreakEvaluator.shouldAutoDisableAllSchedules(
                recentLogsNewestFirst = fiveFailures,
                lastAutoDisableLogId = 0L,
                threshold = 5,
                enabled = false
            )
        )
    }

    @Test
    fun `telegram settings trims whitespace and persists to json file`() {
        val tempDir = Files.createTempDirectory("telegram_settings_test").toFile()
        try {
            val store = TelegramSettingsStore(tempDir)
            val saved = store.save(
                TelegramSettings(
                    phoneName = "  HP-A  ",
                    botToken = " 12345:AAbbCC \n",
                    chatId = "  -1001234567890 ",
                    enabled = true
                )
            )
            assertEquals("HP-A", saved.phoneName)
            assertEquals("12345:AAbbCC", saved.botToken)
            assertEquals("-1001234567890", saved.chatId)
            assertTrue(saved.isReadyToSend())

            val reloadedStore = TelegramSettingsStore(tempDir)
            val reloaded = reloadedStore.settings.value
            assertEquals("HP-A", reloaded.phoneName)
            assertEquals("12345:AAbbCC", reloaded.botToken)
            assertEquals("-1001234567890", reloaded.chatId)
            assertTrue(reloaded.enabled)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `telegram formatter formats log lines truncates at 4000 and parses api responses`() {
        val tz = TimeZone.getTimeZone("UTC")
        val started = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 10, 14, 5, 9)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val log = ExecutionLogEntity(
            id = 1L,
            scheduleId = 2L,
            profileName = "Shopee Checkin",
            triggerSource = "Scheduled",
            startedAtMillis = started,
            finishedAtMillis = started + 1500L,
            result = ExecutionResult.SUCCESS,
            message = "Completed 4/4 steps"
        )
        val formatted = TelegramFormatter.formatLogLine("HP-A", log, tz)
        assertTrue(formatted.startsWith("[HP-A] 14:05:10 "))
        assertTrue(formatted.contains("Shopee Checkin"))
        assertTrue(formatted.contains("Completed 4/4 steps"))

        assertEquals("[HP-A] tes koneksi berhasil", TelegramFormatter.formatTestMessage("HP-A"))
        assertEquals(
            "[HP-A] masih jalan - status terakhir: Idle",
            TelegramFormatter.formatStatusReply("HP-A", "Idle")
        )

        val longText = "x".repeat(4500)
        val truncated = TelegramFormatter.truncateMessage(longText)
        assertEquals(4000, truncated.length)
        assertTrue(truncated.endsWith("..."))

        assertTrue(TelegramFormatter.isStatusCommand("/status"))
        assertTrue(TelegramFormatter.isStatusCommand(" /status@autopos_bot "))
        assertTrue(TelegramFormatter.isStatusCommand("/status arg"))
        assertFalse(TelegramFormatter.isStatusCommand("/start"))
        assertFalse(TelegramFormatter.isStatusCommand("hello /status"))

        val err429 = """{"ok":false,"error_code":429,"description":"Too Many Requests","parameters":{"retry_after":17}}"""
        assertEquals(17L, TelegramFormatter.parseRetryAfterSeconds(err429))
        assertEquals("Too Many Requests", TelegramFormatter.parseErrorDescription(err429))

        val updatesJson = """{"ok":true,"result":[{"update_id":101,"message":{"chat":{"id":-1001234567890},"text":"/status@mybot"}}]}"""
        val parsed = TelegramFormatter.parseUpdates(updatesJson)
        assertNotNull(parsed)
        assertTrue(parsed!!.ok)
        assertEquals(1, parsed.result.size)
        assertEquals(101L, parsed.result[0].updateId)
        assertEquals(-1001234567890L, parsed.result[0].message?.chat?.id)
        assertEquals("/status@mybot", parsed.result[0].message?.text)
    }
}
