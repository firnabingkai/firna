package com.example.telegram

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.ExecutionLogEntity
import com.example.data.model.ExecutionResult
import com.example.service.ExecutionManager
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.StateFlow
import java.net.HttpURLConnection
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class TelegramReporter private constructor(private val appContext: Context) {

    private val settingsStore = TelegramSettingsStore(appContext)
    private val client = TelegramBotClient()
    private val db by lazy { AppDatabase.getInstance(appContext) }
    private val mainHandler = Handler(Looper.getMainLooper())

    val settingsFlow: StateFlow<TelegramSettings> = settingsStore.settings

    private val sendQueue = LinkedBlockingQueue<String>(MAX_QUEUE_SIZE)
    private val isShutdown = AtomicInteger(0)
    private val lastSendTimestampMs = AtomicLong(0L)

    @Volatile
    private var senderThread: Thread? = null

    private val pollerLock = Any()
    private val pollerGeneration = AtomicInteger(0)

    @Volatile
    private var pollerThread: Thread? = null

    @Volatile
    private var activePollConnection: HttpURLConnection? = null

    @Volatile
    private var lastConflictLogAtMs: Long = 0L

    init {
        ensureSenderThreadStarted()
        syncPollerWithSettings(settingsStore.settings.value)
    }

    fun saveAndApplySettings(newSettings: TelegramSettings): TelegramSettings {
        val saved = settingsStore.save(newSettings)
        if (!saved.isReadyToSend()) {
            sendQueue.clear()
        }
        syncPollerWithSettings(saved)
        return saved
    }

    fun enqueueLog(log: ExecutionLogEntity) {
        val current = settingsStore.settings.value
        if (!current.isReadyToSend() || isShutdown.get() == 1) return

        val phoneName = current.effectivePhoneName(defaultPhoneFallback())
        val formatted = TelegramFormatter.formatLogLine(phoneName, log)
        enqueueRawMessage(formatted)
    }

    fun testSend(
        candidateSettings: TelegramSettings,
        onComplete: (success: Boolean, feedbackMessage: String) -> Unit
    ) {
        val clean = candidateSettings.normalized()
        val phoneName = clean.effectivePhoneName(defaultPhoneFallback())
        val testText = TelegramFormatter.formatTestMessage(phoneName)

        Thread({
            val startedAt = System.currentTimeMillis()
            if (clean.botToken.isEmpty() || clean.chatId.isEmpty()) {
                val reason = appContext.getString(R.string.telegram_error_missing_credentials)
                insertDiagnosticLog(
                    startedAt = startedAt,
                    result = ExecutionResult.FAILED,
                    message = appContext.getString(R.string.telegram_log_test_failed, reason)
                )
                postToMain { onComplete(false, reason) }
                return@Thread
            }

            when (val res = client.sendMessage(clean.botToken, clean.chatId, testText)) {
                is TelegramSendResult.Success -> {
                    val okMsg = appContext.getString(R.string.telegram_log_test_success, testText)
                    insertDiagnosticLog(
                        startedAt = startedAt,
                        result = ExecutionResult.SUCCESS,
                        message = okMsg
                    )
                    postToMain { onComplete(true, okMsg) }
                }
                is TelegramSendResult.RateLimited -> {
                    val reason = appContext.getString(R.string.telegram_error_rate_limited, res.retryAfterSeconds)
                    insertDiagnosticLog(
                        startedAt = startedAt,
                        result = ExecutionResult.FAILED,
                        message = appContext.getString(R.string.telegram_log_test_failed, reason)
                    )
                    postToMain { onComplete(false, reason) }
                }
                is TelegramSendResult.ClientError -> {
                    val reason = "HTTP ${res.httpCode}: ${res.reason}"
                    insertDiagnosticLog(
                        startedAt = startedAt,
                        result = ExecutionResult.FAILED,
                        message = appContext.getString(R.string.telegram_log_test_failed, reason)
                    )
                    postToMain { onComplete(false, reason) }
                }
                is TelegramSendResult.TransientError -> {
                    val reason = res.reason
                    insertDiagnosticLog(
                        startedAt = startedAt,
                        result = ExecutionResult.FAILED,
                        message = appContext.getString(R.string.telegram_log_test_failed, reason)
                    )
                    postToMain { onComplete(false, reason) }
                }
            }
        }, "TelegramTestSendThread").apply {
            isDaemon = true
            start()
        }
    }

    fun shutdown() {
        isShutdown.set(1)
        stopPoller()
        sendQueue.clear()
        senderThread?.interrupt()
        senderThread = null
    }

    private fun enqueueRawMessage(message: String) {
        if (isShutdown.get() == 1) return
        ensureSenderThreadStarted()
        val truncated = TelegramFormatter.truncateMessage(message)
        if (!sendQueue.offer(truncated)) {
            sendQueue.poll()
            sendQueue.offer(truncated)
        }
    }

    private fun ensureSenderThreadStarted() {
        if (isShutdown.get() == 1) return
        val existing = senderThread
        if (existing != null && existing.isAlive) return
        synchronized(this) {
            if (senderThread?.isAlive == true || isShutdown.get() == 1) return
            val worker = Thread({ runSenderLoop() }, "TelegramSenderThread").apply {
                isDaemon = true
                start()
            }
            senderThread = worker
        }
    }

    private fun runSenderLoop() {
        while (isShutdown.get() == 0 && !Thread.currentThread().isInterrupted) {
            try {
                val message = sendQueue.take()
                val current = settingsStore.settings.value
                if (!current.isReadyToSend()) continue

                // Respect minimum ~1s gap between consecutive Telegram sends
                val elapsed = System.currentTimeMillis() - lastSendTimestampMs.get()
                if (elapsed in 0 until MIN_SEND_INTERVAL_MS) {
                    Thread.sleep(MIN_SEND_INTERVAL_MS - elapsed)
                }

                sendWithRetry(current.botToken, current.chatId, message)
            } catch (_: InterruptedException) {
                break
            } catch (t: Throwable) {
                Log.w(TAG, "Unexpected error in sender thread", t)
            }
        }
    }

    private fun sendWithRetry(botToken: String, chatId: String, message: String) {
        var transientAttempts = 0
        var rateLimitAttempts = 0
        while (isShutdown.get() == 0 && !Thread.currentThread().isInterrupted) {
            if (!settingsStore.settings.value.isReadyToSend()) return
            when (val result = client.sendMessage(botToken, chatId, message)) {
                is TelegramSendResult.Success -> {
                    lastSendTimestampMs.set(System.currentTimeMillis())
                    return
                }
                is TelegramSendResult.RateLimited -> {
                    rateLimitAttempts++
                    if (rateLimitAttempts > 3) {
                        Log.w(TAG, "Dropped Telegram log after repeated 429 rate limits")
                        return
                    }
                    val waitMs = (result.retryAfterSeconds.coerceIn(1L, 120L) * 1000L) + 250L
                    Thread.sleep(waitMs)
                }
                is TelegramSendResult.ClientError -> {
                    Log.w(TAG, "Telegram client error (${result.httpCode}): ${result.reason}")
                    return
                }
                is TelegramSendResult.TransientError -> {
                    transientAttempts++
                    if (transientAttempts >= 3) {
                        Log.w(TAG, "Dropped Telegram log after retries: ${result.reason}")
                        return
                    }
                    Thread.sleep(2_000L)
                }
            }
        }
    }

    private fun syncPollerWithSettings(settings: TelegramSettings) {
        synchronized(pollerLock) {
            stopPollerLocked()
            if (isShutdown.get() == 1 || !settings.isReadyToSend()) return

            val gen = pollerGeneration.incrementAndGet()
            val thread = Thread(
                { runPollerLoop(settings, gen) },
                "TelegramPollerThread-$gen"
            ).apply {
                isDaemon = true
                start()
            }
            pollerThread = thread
        }
    }

    private fun stopPoller() {
        synchronized(pollerLock) {
            stopPollerLocked()
        }
    }

    private fun stopPollerLocked() {
        pollerGeneration.incrementAndGet()
        runCatching { activePollConnection?.disconnect() }
        activePollConnection = null
        pollerThread?.interrupt()
        pollerThread = null
    }

    private fun runPollerLoop(settings: TelegramSettings, expectedGen: Int) {
        val token = settings.botToken.trim()
        val targetChatId = settings.chatId.trim()
        var nextOffset: Long? = null
        var primed = false

        fun shouldKeepPolling(): Boolean {
            return isShutdown.get() == 0 &&
                pollerGeneration.get() == expectedGen &&
                !Thread.currentThread().isInterrupted &&
                settingsStore.settings.value.isReadyToSend()
        }

        // 1. Prime offset on first start to skip all older messages
        while (shouldKeepPolling() && !primed) {
            try {
                val res = client.getUpdates(
                    botToken = token,
                    offset = -1L,
                    timeoutSeconds = 0,
                    onConnectionOpened = { activePollConnection = it }
                )
                activePollConnection = null
                if (!shouldKeepPolling()) return

                when (res) {
                    is TelegramPollResult.Success -> {
                        val maxId = res.updates.maxOfOrNull { it.updateId }
                        if (maxId != null) {
                            nextOffset = maxId + 1L
                        }
                        primed = true
                    }
                    is TelegramPollResult.Conflict409 -> {
                        logConflictWarningOncePerMinute()
                        Thread.sleep(CONFLICT_RETRY_DELAY_MS)
                    }
                    is TelegramPollResult.RateLimited -> {
                        Thread.sleep((res.retryAfterSeconds.coerceIn(1L, 120L) * 1000L) + 250L)
                    }
                    is TelegramPollResult.ClientError -> {
                        Thread.sleep(15_000L)
                    }
                    is TelegramPollResult.TransientError -> {
                        Thread.sleep(5_000L)
                    }
                }
            } catch (_: InterruptedException) {
                return
            } catch (t: Throwable) {
                Log.w(TAG, "Poller prime error", t)
                runCatching { Thread.sleep(5_000L) }
            }
        }

        // 2. Long polling loop (timeout = 30s)
        while (shouldKeepPolling()) {
            try {
                val res = client.getUpdates(
                    botToken = token,
                    offset = nextOffset,
                    timeoutSeconds = POLL_TIMEOUT_SECONDS,
                    onConnectionOpened = { activePollConnection = it }
                )
                activePollConnection = null
                if (!shouldKeepPolling()) return

                when (res) {
                    is TelegramPollResult.Success -> {
                        for (update in res.updates.sortedBy { it.updateId }) {
                            nextOffset = update.updateId + 1L
                            val msg = update.message ?: update.channelPost ?: continue
                            val incomingChatId = msg.chat?.id?.toString() ?: continue
                            if (incomingChatId != targetChatId) continue

                            if (TelegramFormatter.isStatusCommand(msg.text)) {
                                val current = settingsStore.settings.value
                                val phoneName = current.effectivePhoneName(defaultPhoneFallback())
                                val summary = buildCurrentStatusSummary()
                                val reply = TelegramFormatter.formatStatusReply(phoneName, summary)
                                enqueueRawMessage(reply)
                            }
                        }
                    }
                    is TelegramPollResult.Conflict409 -> {
                        logConflictWarningOncePerMinute()
                        Thread.sleep(CONFLICT_RETRY_DELAY_MS)
                    }
                    is TelegramPollResult.RateLimited -> {
                        Thread.sleep((res.retryAfterSeconds.coerceIn(1L, 120L) * 1000L) + 250L)
                    }
                    is TelegramPollResult.ClientError -> {
                        Thread.sleep(15_000L)
                    }
                    is TelegramPollResult.TransientError -> {
                        Thread.sleep(5_000L)
                    }
                }
            } catch (_: InterruptedException) {
                return
            } catch (t: Throwable) {
                Log.w(TAG, "Poller loop error", t)
                runCatching { Thread.sleep(5_000L) }
            }
        }
    }

    private fun buildCurrentStatusSummary(): String {
        val exec = ExecutionManager.getInstance(appContext).executionState.value
        if (exec.isRunning) {
            return appContext.getString(
                R.string.telegram_status_running,
                exec.activeTitle,
                exec.currentStepIndex + 1,
                exec.totalSteps,
                exec.currentStepSummary
            )
        }
        val latestLog = runCatching {
            runBlocking { db.executionLogDao().getRecentLogs(limit = 1).firstOrNull() }
        }.getOrNull()
        if (latestLog != null) {
            val timeStr = TelegramFormatter.formatTimeHms(
                latestLog.finishedAtMillis.takeIf { it > 0L } ?: latestLog.startedAtMillis
            )
            return "${latestLog.profileName} - ${latestLog.result.name} ($timeStr): ${latestLog.message}"
        }
        return appContext.getString(R.string.telegram_status_idle)
    }

    private fun logConflictWarningOncePerMinute() {
        val now = System.currentTimeMillis()
        if (now - lastConflictLogAtMs < 60_000L) return
        lastConflictLogAtMs = now
        insertDiagnosticLog(
            startedAt = now,
            result = ExecutionResult.STOPPED,
            message = appContext.getString(R.string.telegram_warning_conflict_409)
        )
    }

    private fun insertDiagnosticLog(
        startedAt: Long,
        result: ExecutionResult,
        message: String
    ) {
        val now = System.currentTimeMillis()
        runCatching {
            runBlocking {
                db.executionLogDao().insertLog(
                    ExecutionLogEntity(
                        scheduleId = null,
                        profileName = "Telegram",
                        triggerSource = "Telegram",
                        startedAtMillis = startedAt,
                        finishedAtMillis = now,
                        result = result,
                        message = message
                    )
                )
            }
        }
    }

    private fun defaultPhoneFallback(): String = Build.MODEL.orEmpty().trim().ifEmpty { "HP" }

    private fun postToMain(block: () -> Unit) {
        mainHandler.post(block)
    }

    companion object {
        private const val TAG = "TelegramReporter"
        private const val MAX_QUEUE_SIZE = 500
        private const val MIN_SEND_INTERVAL_MS = 1_000L
        private const val POLL_TIMEOUT_SECONDS = 30
        private const val CONFLICT_RETRY_DELAY_MS = 10_000L

        @Volatile
        private var INSTANCE: TelegramReporter? = null

        fun getInstance(context: Context): TelegramReporter {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: TelegramReporter(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
