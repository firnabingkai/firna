package com.example.data.model

import com.example.data.local.ExecutionLogEntity

object FailureStreakEvaluator {
    const val AUTO_DISABLE_THRESHOLD = 3

    /**
     * Evaluates recent logs ordered newest-first. Returns true when at least [threshold]
     * consecutive [ExecutionResult.FAILED] logs exist strictly after [lastAutoDisableLogId].
     */
    fun shouldAutoDisableAllSchedules(
        recentLogsNewestFirst: List<ExecutionLogEntity>,
        lastAutoDisableLogId: Long,
        threshold: Int = AUTO_DISABLE_THRESHOLD,
        enabled: Boolean = true
    ): Boolean {
        if (!enabled || threshold <= 0) return false
        var consecutiveFailures = 0
        for (log in recentLogsNewestFirst) {
            if (log.id <= lastAutoDisableLogId) break
            if (log.result == ExecutionResult.FAILED) {
                consecutiveFailures++
                if (consecutiveFailures >= threshold) return true
            } else {
                break
            }
        }
        return false
    }
}
