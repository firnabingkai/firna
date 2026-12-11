package com.example.ui.schedules

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.TapFlowApp
import com.example.data.local.ScheduleEntity
import com.example.data.model.ScheduleEncoding
import com.example.data.model.TimeOfDay
import com.example.data.model.TimeRange
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ScheduleEditorUiState(
    val isLoading: Boolean = true,
    val scheduleId: Long = 0L,
    val name: String = "",
    val isEnabled: Boolean = true,
    val selectedTapFlowId: Long? = null,
    val timeRanges: List<TimeRange> = listOf(TimeRange(TimeOfDay(9, 0), TimeOfDay(9, 15))),
    val daysOfWeek: Set<Int> = ScheduleEncoding.ALL_DAYS.toSet(),
    val isSaving: Boolean = false
)

class ScheduleEditorViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as TapFlowApp).repository

    private val _uiState = MutableStateFlow(ScheduleEditorUiState())
    val uiState: StateFlow<ScheduleEditorUiState> = _uiState.asStateFlow()

    private var loadedScheduleId: Long? = null

    fun loadSchedule(scheduleId: Long) {
        if (loadedScheduleId == scheduleId && !_uiState.value.isLoading) return
        loadedScheduleId = scheduleId
        val defaultName = getApplication<Application>().getString(R.string.default_new_schedule_name)
        if (scheduleId == 0L) {
            _uiState.value = ScheduleEditorUiState(
                isLoading = false,
                scheduleId = 0L,
                name = defaultName,
                isEnabled = true,
                selectedTapFlowId = null,
                timeRanges = listOf(TimeRange(TimeOfDay(9, 0), TimeOfDay(9, 15))),
                daysOfWeek = ScheduleEncoding.ALL_DAYS.toSet()
            )
            return
        }

        _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            val loaded = repository.getSchedule(scheduleId)
            if (loaded == null) {
                _uiState.value = ScheduleEditorUiState(
                    isLoading = false,
                    scheduleId = 0L,
                    name = defaultName
                )
            } else {
                val sched = loaded.schedule
                _uiState.value = ScheduleEditorUiState(
                    isLoading = false,
                    scheduleId = sched.id,
                    name = sched.name,
                    isEnabled = sched.isEnabled,
                    selectedTapFlowId = sched.tapFlowId,
                    timeRanges = ScheduleEncoding.parseTimeRanges(sched.timeRangesCsv)
                        .ifEmpty { listOf(TimeRange(TimeOfDay(9, 0), TimeOfDay(9, 15))) },
                    daysOfWeek = ScheduleEncoding.parseDays(sched.daysCsv)
                        .ifEmpty { ScheduleEncoding.ALL_DAYS.toSet() }
                )
            }
        }
    }

    fun updateName(name: String) {
        _uiState.update { it.copy(name = name) }
    }

    fun selectTapFlow(tapFlowId: Long?) {
        _uiState.update { it.copy(selectedTapFlowId = tapFlowId) }
    }

    fun addTimeRange(range: TimeRange) {
        _uiState.update { state ->
            state.copy(timeRanges = (state.timeRanges + range).distinct().sorted())
        }
    }

    fun removeTimeRange(range: TimeRange) {
        _uiState.update { state ->
            val remaining = state.timeRanges.filterNot { it == range }
            if (remaining.isEmpty()) state else state.copy(timeRanges = remaining)
        }
    }

    fun toggleDay(isoDay: Int) {
        _uiState.update { state ->
            val updated = if (isoDay in state.daysOfWeek) {
                if (state.daysOfWeek.size > 1) state.daysOfWeek - isoDay else state.daysOfWeek
            } else {
                state.daysOfWeek + isoDay
            }
            state.copy(daysOfWeek = updated)
        }
    }

    fun setDaysPreset(days: Set<Int>) {
        if (days.isEmpty()) return
        _uiState.update { it.copy(daysOfWeek = days) }
    }

    fun saveSchedule(onSaved: (Long) -> Unit) {
        val current = _uiState.value
        val fallbackName = getApplication<Application>().getString(R.string.default_untitled_schedule)
        val cleanName = current.name.trim().ifEmpty { fallbackName }
        _uiState.update { it.copy(isSaving = true) }

        viewModelScope.launch {
            val savedId = repository.saveSchedule(
                ScheduleEntity(
                    id = current.scheduleId,
                    name = cleanName,
                    tapFlowId = current.selectedTapFlowId,
                    isEnabled = current.isEnabled,
                    timeRangesCsv = ScheduleEncoding.encodeTimeRanges(current.timeRanges),
                    daysCsv = ScheduleEncoding.encodeDays(current.daysOfWeek)
                )
            )
            _uiState.update { it.copy(isSaving = false, scheduleId = savedId, name = cleanName) }
            loadedScheduleId = savedId
            onSaved(savedId)
        }
    }
}
