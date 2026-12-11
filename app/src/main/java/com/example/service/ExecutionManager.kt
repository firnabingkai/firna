package com.example.service

import android.content.Context
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.AppSettings
import com.example.data.local.ExecutionLogEntity
import com.example.data.local.ScheduleWithDetails
import com.example.data.local.StepEntity
import com.example.data.local.TapFlowWithSteps
import com.example.data.model.ExecutionResult
import com.example.data.model.FailureStreakEvaluator
import com.example.data.model.StepType
import com.example.scheduler.AlarmScheduler
import com.example.telegram.TelegramReporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ExecutionState(
    val isRunning: Boolean = false,
    val activeScheduleId: Long? = null,
    val activeTapFlowId: Long? = null,
    val activeTitle: String = "",
    val currentStepIndex: Int = 0,
    val totalSteps: Int = 0,
    val currentStepSummary: String = ""
)

class ExecutionManager private constructor(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val db by lazy { AppDatabase.getInstance(appContext) }
    private val appSettings by lazy { AppSettings.getInstance(appContext) }
    private var activeJob: Job? = null

    private val _executionState = MutableStateFlow(ExecutionState())
    val executionState: StateFlow<ExecutionState> = _executionState.asStateFlow()

    fun runSchedule(scheduleWithDetails: ScheduleWithDetails, triggerSource: String) {
        val schedule = scheduleWithDetails.schedule
        val flow = scheduleWithDetails.tapFlowWithSteps
        if (flow == null) {
            scope.launch {
                val now = System.currentTimeMillis()
                recordFailureAndEvaluateStreak(
                    scheduleId = schedule.id,
                    profileName = schedule.name,
                    triggerSource = triggerSource,
                    startedAtMillis = now,
                    message = appContext.getString(R.string.msg_no_tap_flow_for_schedule)
                )
            }
            return
        }

        executeSteps(
            scheduleId = schedule.id,
            tapFlowId = flow.tapFlow.id,
            displayTitle = schedule.name,
            steps = flow.orderedSteps,
            triggerSource = triggerSource
        )
    }

    fun runTapFlow(tapFlowWithSteps: TapFlowWithSteps, triggerSource: String = appContext.getString(R.string.trigger_manual)) {
        executeSteps(
            scheduleId = null,
            tapFlowId = tapFlowWithSteps.tapFlow.id,
            displayTitle = tapFlowWithSteps.tapFlow.name,
            steps = tapFlowWithSteps.orderedSteps,
            triggerSource = triggerSource
        )
    }

    fun runTapFlowById(tapFlowId: Long, triggerSource: String = appContext.getString(R.string.trigger_manual)) {
        scope.launch {
            val flow = withContext(Dispatchers.IO) {
                db.tapFlowDao().getTapFlowWithSteps(tapFlowId)
            }
            if (flow != null) {
                runTapFlow(flow, triggerSource)
            }
        }
    }

    private fun executeSteps(
        scheduleId: Long?,
        tapFlowId: Long,
        displayTitle: String,
        steps: List<StepEntity>,
        triggerSource: String
    ) {
        activeJob?.cancel()
        val startedAt = System.currentTimeMillis()

        activeJob = scope.launch {
            val service = TapAccessibilityService.instance
            if (service == null) {
                recordFailureAndEvaluateStreak(
                    scheduleId = scheduleId,
                    profileName = displayTitle,
                    triggerSource = triggerSource,
                    startedAtMillis = startedAt,
                    message = appContext.getString(R.string.msg_accessibility_not_enabled)
                )
                _executionState.value = ExecutionState()
                return@launch
            }

            if (steps.isEmpty()) {
                recordFailureAndEvaluateStreak(
                    scheduleId = scheduleId,
                    profileName = displayTitle,
                    triggerSource = triggerSource,
                    startedAtMillis = startedAt,
                    message = appContext.getString(R.string.msg_tap_flow_empty)
                )
                _executionState.value = ExecutionState()
                return@launch
            }

            var currentIndex = 0
            try {
                for ((index, step) in steps.withIndex()) {
                    ensureActive()
                    currentIndex = index
                    val summary = when (step.type) {
                        StepType.TAP -> "Tap (${step.x1}, ${step.y1})"
                        StepType.WAIT -> "${appContext.getString(R.string.default_step_wait)} ${step.durationMs} ms"
                        StepType.SWIPE -> "${appContext.getString(R.string.badge_swipe)} (${step.x1},${step.y1}) → (${step.x2},${step.y2})"
                        StepType.OPEN_APP -> "${appContext.getString(R.string.default_step_open_app)} ${step.packageName}"
                        StepType.CLICK_BY_TEXT -> "\"${step.textQuery}\""
                        StepType.CHECKER -> "${appContext.getString(R.string.badge_checker)} \"${step.textQuery}\""
                    }
                    _executionState.value = ExecutionState(
                        isRunning = true,
                        activeScheduleId = scheduleId,
                        activeTapFlowId = tapFlowId,
                        activeTitle = displayTitle,
                        currentStepIndex = index,
                        totalSteps = steps.size,
                        currentStepSummary = summary
                    )
                    FloatingStopOverlay.showOrUpdate(
                        context = appContext,
                        profileName = displayTitle,
                        stepLabel = "${index + 1}/${steps.size}: $summary",
                        onStopClick = { stopExecution() }
                    )

                    val checkerTimeoutMs = appSettings.checkerTimeoutMs.value
                    val stepOk = when (step.type) {
                        StepType.TAP -> service.performTap(step.x1, step.y1)
                        StepType.WAIT -> {
                            delay(step.durationMs.coerceAtLeast(0L))
                            true
                        }
                        StepType.SWIPE -> service.performSwipe(
                            step.x1,
                            step.y1,
                            step.x2,
                            step.y2,
                            step.durationMs
                        )
                        StepType.OPEN_APP -> service.openApp(step.packageName)
                        StepType.CLICK_BY_TEXT -> service.clickByText(step.textQuery, step.exactMatch)
                        StepType.CHECKER -> service.checkTextExists(
                            query = step.textQuery,
                            exactMatch = step.exactMatch,
                            timeoutMs = checkerTimeoutMs
                        )
                    }

                    if (!stepOk) {
                        if (step.type == StepType.CHECKER) {
                            FloatingStopOverlay.dismiss()
                            service.closeCurrentAppFromRecents()
                        }
                        val timeoutSec = "%.1fs".format(checkerTimeoutMs / 1000f)
                        val failureReason = when (step.type) {
                            StepType.OPEN_APP -> appContext.getString(R.string.msg_could_not_launch, step.packageName)
                            StepType.CLICK_BY_TEXT -> appContext.getString(R.string.msg_text_not_found, step.textQuery)
                            StepType.CHECKER -> appContext.getString(R.string.msg_checker_failed, step.textQuery, timeoutSec)
                            else -> appContext.getString(R.string.msg_gesture_failed, index + 1, steps.size)
                        }
                        recordFailureAndEvaluateStreak(
                            scheduleId = scheduleId,
                            profileName = displayTitle,
                            triggerSource = triggerSource,
                            startedAtMillis = startedAt,
                            message = failureReason
                        )
                        return@launch
                    }
                }

                withContext(NonCancellable + Dispatchers.IO) {
                    val successLog = ExecutionLogEntity(
                        scheduleId = scheduleId,
                        profileName = displayTitle,
                        triggerSource = triggerSource,
                        startedAtMillis = startedAt,
                        finishedAtMillis = System.currentTimeMillis(),
                        result = ExecutionResult.SUCCESS,
                        message = appContext.getString(R.string.msg_completed_steps, steps.size, steps.size)
                    )
                    db.executionLogDao().insertLog(successLog)
                    TelegramReporter.getInstance(appContext).enqueueLog(successLog)
                }
            } catch (_: CancellationException) {
                withContext(NonCancellable + Dispatchers.IO) {
                    val stoppedLog = ExecutionLogEntity(
                        scheduleId = scheduleId,
                        profileName = displayTitle,
                        triggerSource = triggerSource,
                        startedAtMillis = startedAt,
                        finishedAtMillis = System.currentTimeMillis(),
                        result = ExecutionResult.STOPPED,
                        message = appContext.getString(R.string.msg_stopped_at_step, currentIndex + 1, steps.size)
                    )
                    db.executionLogDao().insertLog(stoppedLog)
                    TelegramReporter.getInstance(appContext).enqueueLog(stoppedLog)
                }
            } catch (t: Throwable) {
                recordFailureAndEvaluateStreak(
                    scheduleId = scheduleId,
                    profileName = displayTitle,
                    triggerSource = triggerSource,
                    startedAtMillis = startedAt,
                    message = t.message ?: appContext.getString(R.string.msg_unexpected_error)
                )
            } finally {
                FloatingStopOverlay.dismiss()
                _executionState.value = ExecutionState()
            }
        }
    }

    private suspend fun recordFailureAndEvaluateStreak(
        scheduleId: Long?,
        profileName: String,
        triggerSource: String,
        startedAtMillis: Long,
        message: String
    ) {
        withContext(NonCancellable + Dispatchers.IO) {
            val baseLog = ExecutionLogEntity(
                scheduleId = scheduleId,
                profileName = profileName,
                triggerSource = triggerSource,
                startedAtMillis = startedAtMillis,
                finishedAtMillis = System.currentTimeMillis(),
                result = ExecutionResult.FAILED,
                message = message
            )
            val insertedId = db.executionLogDao().insertLog(baseLog)
            var finalMessage = message
            val autoDisableEnabled = appSettings.autoDisableEnabled.value
            val threshold = appSettings.autoDisableThreshold.value
            if (autoDisableEnabled) {
                val recentLogs = db.executionLogDao().getRecentLogs(
                    limit = (threshold + 5).coerceIn(10, 200)
                )
                if (FailureStreakEvaluator.shouldAutoDisableAllSchedules(
                        recentLogsNewestFirst = recentLogs,
                        lastAutoDisableLogId = appSettings.lastAutoDisableLogId,
                        threshold = threshold,
                        enabled = true
                    )
                ) {
                    appSettings.setLastAutoDisableLogId(insertedId)
                    db.scheduleDao().disableAllSchedules()
                    AlarmScheduler(appContext).resyncAllAlarms()
                    finalMessage = "$message — ${appContext.getString(R.string.msg_auto_disabled_all_schedules, threshold)}"
                    db.executionLogDao().updateLogMessage(
                        logId = insertedId,
                        message = finalMessage
                    )
                }
            }
            TelegramReporter.getInstance(appContext).enqueueLog(
                baseLog.copy(id = insertedId, message = finalMessage)
            )
        }
    }

    fun stopExecution() {
        activeJob?.cancel()
        activeJob = null
        FloatingStopOverlay.dismiss()
        _executionState.value = ExecutionState()
    }

    companion object {
        @Volatile
        private var INSTANCE: ExecutionManager? = null

        fun getInstance(context: Context): ExecutionManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: ExecutionManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
