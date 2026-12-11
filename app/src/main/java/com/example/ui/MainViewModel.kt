package com.example.ui

import android.app.Application
import android.content.ContentResolver
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.TapFlowApp
import com.example.data.local.AppSettings
import com.example.data.local.ExecutionLogEntity
import com.example.data.local.ScheduleWithDetails
import com.example.data.local.TapFlowWithSteps
import com.example.service.ExecutionState
import com.example.service.TapAccessibilityService
import com.example.telegram.TelegramSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SystemStatus(
    val accessibilityEnabled: Boolean = false,
    val exactAlarmAllowed: Boolean = true,
    val batteryOptimizationIgnored: Boolean = false,
    val overlayAllowed: Boolean = false
)

data class InstalledAppInfo(
    val label: String,
    val packageName: String
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as TapFlowApp
    private val repository = app.repository
    private val executionManager = app.executionManager
    private val alarmScheduler = app.alarmScheduler

    val schedules: StateFlow<List<ScheduleWithDetails>> = repository.schedulesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val tapFlows: StateFlow<List<TapFlowWithSteps>> = repository.tapFlowsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val logs: StateFlow<List<ExecutionLogEntity>> = repository.logsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val appSettings = AppSettings.getInstance(application)
    private val telegramReporter = app.telegramReporter

    val executionState: StateFlow<ExecutionState> = executionManager.executionState
    val checkerTimeoutMs: StateFlow<Long> = appSettings.checkerTimeoutMs
    val autoDisableEnabled: StateFlow<Boolean> = appSettings.autoDisableEnabled
    val autoDisableThreshold: StateFlow<Int> = appSettings.autoDisableThreshold
    val telegramSettings: StateFlow<TelegramSettings> = telegramReporter.settingsFlow

    private val _isTelegramTesting = MutableStateFlow(false)
    val isTelegramTesting: StateFlow<Boolean> = _isTelegramTesting.asStateFlow()

    private val _telegramTestFeedback = MutableStateFlow<Pair<Boolean, String>?>(null)
    val telegramTestFeedback: StateFlow<Pair<Boolean, String>?> = _telegramTestFeedback.asStateFlow()

    private val _systemStatus = MutableStateFlow(SystemStatus())
    val systemStatus: StateFlow<SystemStatus> = _systemStatus.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _uiMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val uiMessages: SharedFlow<String> = _uiMessages.asSharedFlow()

    init {
        refreshSystemStatus()
    }

    private fun str(resId: Int, vararg args: Any): String =
        getApplication<Application>().getString(resId, *args)

    fun refreshSystemStatus() {
        val ctx = getApplication<Application>()
        val powerManager = ctx.getSystemService(PowerManager::class.java)
        val batteryIgnored = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            powerManager?.isIgnoringBatteryOptimizations(ctx.packageName) ?: false
        } else {
            true
        }
        _systemStatus.value = SystemStatus(
            accessibilityEnabled = TapAccessibilityService.isServiceEnabled(ctx),
            exactAlarmAllowed = alarmScheduler.canScheduleExactAlarms(),
            batteryOptimizationIgnored = batteryIgnored,
            overlayAllowed = Settings.canDrawOverlays(ctx)
        )
    }

    fun runScheduleById(scheduleId: Long) {
        refreshSystemStatus()
        val ctx = getApplication<Application>()
        if (!TapAccessibilityService.isServiceEnabled(ctx)) {
            _uiMessages.tryEmit(str(R.string.msg_enable_accessibility_first))
        }
        viewModelScope.launch {
            val loaded = repository.getSchedule(scheduleId)
            if (loaded != null) {
                executionManager.runSchedule(loaded, triggerSource = str(R.string.trigger_manual))
            }
        }
    }

    fun runTapFlow(tapFlow: TapFlowWithSteps) {
        refreshSystemStatus()
        if (!TapAccessibilityService.isServiceEnabled(getApplication())) {
            _uiMessages.tryEmit(str(R.string.msg_enable_accessibility_first))
        }
        executionManager.runTapFlow(tapFlow, triggerSource = str(R.string.trigger_manual))
    }

    fun runTapFlowById(tapFlowId: Long) {
        refreshSystemStatus()
        if (!TapAccessibilityService.isServiceEnabled(getApplication())) {
            _uiMessages.tryEmit(str(R.string.msg_enable_accessibility_first))
        }
        executionManager.runTapFlowById(tapFlowId, triggerSource = str(R.string.trigger_manual))
    }

    fun stopExecution() {
        executionManager.stopExecution()
        _uiMessages.tryEmit(str(R.string.msg_stopping_execution))
    }

    fun updateCheckerTimeoutMs(timeoutMs: Long) {
        appSettings.setCheckerTimeoutMs(timeoutMs)
    }

    fun updateAutoDisableEnabled(enabled: Boolean) {
        appSettings.setAutoDisableEnabled(enabled)
    }

    fun updateAutoDisableThreshold(threshold: Int) {
        appSettings.setAutoDisableThreshold(threshold)
    }

    fun saveTelegramSettings(settings: TelegramSettings) {
        telegramReporter.saveAndApplySettings(settings)
        _uiMessages.tryEmit(str(R.string.telegram_settings_saved))
    }

    fun testTelegramSend(settings: TelegramSettings) {
        if (_isTelegramTesting.value) return
        _isTelegramTesting.value = true
        _telegramTestFeedback.value = null
        telegramReporter.testSend(settings) { ok, message ->
            _isTelegramTesting.value = false
            _telegramTestFeedback.value = ok to message
            _uiMessages.tryEmit(message)
        }
    }

    fun toggleScheduleEnabled(scheduleId: Long, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleScheduleEnabled(scheduleId, enabled)
        }
    }

    fun deleteSchedule(scheduleId: Long) {
        viewModelScope.launch {
            repository.deleteSchedule(scheduleId)
            _uiMessages.tryEmit(str(R.string.schedule_deleted))
        }
    }

    fun duplicateSchedule(scheduleId: Long) {
        viewModelScope.launch {
            val newId = repository.duplicateSchedule(scheduleId)
            if (newId != null) {
                _uiMessages.tryEmit(str(R.string.schedule_duplicated))
            }
        }
    }

    fun deleteTapFlow(tapFlowId: Long) {
        viewModelScope.launch {
            repository.deleteTapFlow(tapFlowId)
            _uiMessages.tryEmit(str(R.string.tap_flow_deleted))
        }
    }

    fun duplicateTapFlow(tapFlowId: Long) {
        viewModelScope.launch {
            val newId = repository.duplicateTapFlow(tapFlowId)
            if (newId != null) {
                _uiMessages.tryEmit(str(R.string.tap_flow_duplicated))
            }
        }
    }

    fun exportAllTapFlows(contentResolver: ContentResolver, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val json = repository.exportAllTapFlowsJson()
                withContext(Dispatchers.IO) {
                    contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Cannot open output file")
                }
            }.onSuccess {
                _uiMessages.tryEmit(str(R.string.exported_all_flows))
            }.onFailure { err ->
                _uiMessages.tryEmit(str(R.string.export_failed, err.message ?: ""))
            }
        }
    }

    fun exportSingleTapFlow(contentResolver: ContentResolver, tapFlowId: Long, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val json = repository.exportTapFlowJson(tapFlowId) ?: error("Tap Flow not found")
                withContext(Dispatchers.IO) {
                    contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Cannot open output file")
                }
            }.onSuccess {
                _uiMessages.tryEmit(str(R.string.exported_single_flow))
            }.onFailure { err ->
                _uiMessages.tryEmit(str(R.string.export_failed, err.message ?: ""))
            }
        }
    }

    fun importTapFlows(contentResolver: ContentResolver, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val json = withContext(Dispatchers.IO) {
                    contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("Cannot read file")
                }
                repository.importTapFlowsJson(json)
            }.onSuccess { count ->
                _uiMessages.tryEmit(str(R.string.imported_flows_count, count))
            }.onFailure { err ->
                _uiMessages.tryEmit(str(R.string.import_failed, err.message ?: ""))
            }
        }
    }

    fun clearLogs() {
        viewModelScope.launch {
            repository.clearLogs()
            _uiMessages.tryEmit(str(R.string.logs_cleared))
        }
    }

    fun loadInstalledApps(packageManager: PackageManager) {
        if (_installedApps.value.isNotEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val apps = packageManager.queryIntentActivities(intent, 0)
                .mapNotNull { resolveInfo ->
                    val pkg = resolveInfo.activityInfo?.packageName ?: return@mapNotNull null
                    val label = resolveInfo.loadLabel(packageManager)?.toString()?.trim().orEmpty()
                    InstalledAppInfo(
                        label = label.ifEmpty { pkg },
                        packageName = pkg
                    )
                }
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase() }
            _installedApps.value = apps
        }
    }
}
