package com.example.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppSettings private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _checkerTimeoutMs = MutableStateFlow(
        prefs.getLong(KEY_CHECKER_TIMEOUT_MS, DEFAULT_CHECKER_TIMEOUT_MS)
            .coerceIn(MIN_CHECKER_TIMEOUT_MS, MAX_CHECKER_TIMEOUT_MS)
    )
    val checkerTimeoutMs: StateFlow<Long> = _checkerTimeoutMs.asStateFlow()

    private val _autoDisableEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_AUTO_DISABLE_ENABLED, DEFAULT_AUTO_DISABLE_ENABLED)
    )
    val autoDisableEnabled: StateFlow<Boolean> = _autoDisableEnabled.asStateFlow()

    private val _autoDisableThreshold = MutableStateFlow(
        prefs.getInt(KEY_AUTO_DISABLE_THRESHOLD, DEFAULT_AUTO_DISABLE_THRESHOLD)
            .coerceIn(MIN_AUTO_DISABLE_THRESHOLD, MAX_AUTO_DISABLE_THRESHOLD)
    )
    val autoDisableThreshold: StateFlow<Int> = _autoDisableThreshold.asStateFlow()

    val lastAutoDisableLogId: Long
        get() = prefs.getLong(KEY_LAST_AUTO_DISABLE_LOG_ID, 0L)

    fun setCheckerTimeoutMs(timeoutMs: Long) {
        val clamped = timeoutMs.coerceIn(MIN_CHECKER_TIMEOUT_MS, MAX_CHECKER_TIMEOUT_MS)
        prefs.edit().putLong(KEY_CHECKER_TIMEOUT_MS, clamped).apply()
        _checkerTimeoutMs.value = clamped
    }

    fun setAutoDisableEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_DISABLE_ENABLED, enabled).apply()
        _autoDisableEnabled.value = enabled
    }

    fun setAutoDisableThreshold(threshold: Int) {
        val clamped = threshold.coerceIn(MIN_AUTO_DISABLE_THRESHOLD, MAX_AUTO_DISABLE_THRESHOLD)
        prefs.edit().putInt(KEY_AUTO_DISABLE_THRESHOLD, clamped).apply()
        _autoDisableThreshold.value = clamped
    }

    fun setLastAutoDisableLogId(logId: Long) {
        prefs.edit().putLong(KEY_LAST_AUTO_DISABLE_LOG_ID, logId).apply()
    }

    companion object {
        private const val PREFS_NAME = "autopos_settings"
        private const val KEY_CHECKER_TIMEOUT_MS = "checker_timeout_ms"
        private const val KEY_AUTO_DISABLE_ENABLED = "auto_disable_on_failure_enabled"
        private const val KEY_AUTO_DISABLE_THRESHOLD = "auto_disable_failure_threshold"
        private const val KEY_LAST_AUTO_DISABLE_LOG_ID = "last_auto_disable_log_id"

        const val DEFAULT_CHECKER_TIMEOUT_MS = 1_000L
        const val MIN_CHECKER_TIMEOUT_MS = 100L
        const val MAX_CHECKER_TIMEOUT_MS = 60_000L

        const val DEFAULT_AUTO_DISABLE_ENABLED = true
        const val DEFAULT_AUTO_DISABLE_THRESHOLD = 3
        const val MIN_AUTO_DISABLE_THRESHOLD = 1
        const val MAX_AUTO_DISABLE_THRESHOLD = 99

        @Volatile
        private var INSTANCE: AppSettings? = null

        fun getInstance(context: Context): AppSettings {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AppSettings(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
