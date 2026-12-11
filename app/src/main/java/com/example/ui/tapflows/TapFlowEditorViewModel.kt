package com.example.ui.tapflows

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.TapFlowApp
import com.example.data.export.TapFlowJsonSerializer
import com.example.data.local.StepEntity
import com.example.data.local.TapFlowEntity
import com.example.data.model.StepType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class StepDraft(
    val uid: String = UUID.randomUUID().toString(),
    val title: String = "",
    val type: StepType,
    val x1: Int = 540,
    val y1: Int = 1000,
    val x2: Int = 540,
    val y2: Int = 500,
    val durationMs: Long = 500L,
    val packageName: String = "",
    val textQuery: String = "",
    val exactMatch: Boolean = false
)

data class TapFlowEditorUiState(
    val isLoading: Boolean = true,
    val tapFlowId: Long = 0L,
    val name: String = "",
    val steps: List<StepDraft> = emptyList(),
    val isSaving: Boolean = false
)

class TapFlowEditorViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as TapFlowApp).repository

    private val _uiState = MutableStateFlow(TapFlowEditorUiState())
    val uiState: StateFlow<TapFlowEditorUiState> = _uiState.asStateFlow()

    private var loadedTapFlowId: Long? = null

    fun loadTapFlow(tapFlowId: Long, force: Boolean = false) {
        if (!force && loadedTapFlowId == tapFlowId && !_uiState.value.isLoading) return
        loadedTapFlowId = tapFlowId
        val defaultName = getApplication<Application>().getString(R.string.default_new_tap_flow_name)
        if (tapFlowId == 0L) {
            _uiState.value = TapFlowEditorUiState(
                isLoading = false,
                tapFlowId = 0L,
                name = defaultName,
                steps = emptyList()
            )
            return
        }

        _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            val loaded = repository.getTapFlow(tapFlowId)
            if (loaded == null) {
                _uiState.value = TapFlowEditorUiState(
                    isLoading = false,
                    tapFlowId = 0L,
                    name = defaultName
                )
            } else {
                _uiState.value = TapFlowEditorUiState(
                    isLoading = false,
                    tapFlowId = loaded.tapFlow.id,
                    name = loaded.tapFlow.name,
                    steps = loaded.orderedSteps.map { step ->
                        StepDraft(
                            title = step.title,
                            type = step.type,
                            x1 = step.x1,
                            y1 = step.y1,
                            x2 = step.x2,
                            y2 = step.y2,
                            durationMs = step.durationMs,
                            packageName = step.packageName,
                            textQuery = step.textQuery,
                            exactMatch = step.exactMatch
                        )
                    }
                )
            }
        }
    }

    fun updateName(name: String) {
        _uiState.update { it.copy(name = name) }
    }

    fun addStep(type: StepType): StepDraft {
        val defaultStep = when (type) {
            StepType.TAP -> StepDraft(type = StepType.TAP, x1 = 540, y1 = 1200)
            StepType.WAIT -> StepDraft(type = StepType.WAIT, durationMs = 1000L)
            StepType.SWIPE -> StepDraft(
                type = StepType.SWIPE,
                x1 = 540,
                y1 = 1500,
                x2 = 540,
                y2 = 600,
                durationMs = 350L
            )
            StepType.OPEN_APP -> StepDraft(type = StepType.OPEN_APP, packageName = "")
            StepType.CLICK_BY_TEXT -> StepDraft(type = StepType.CLICK_BY_TEXT, textQuery = "")
            StepType.CHECKER -> StepDraft(type = StepType.CHECKER, textQuery = "")
        }
        _uiState.update { it.copy(steps = it.steps + defaultStep) }
        return defaultStep
    }

    fun updateStep(uid: String, transform: (StepDraft) -> StepDraft) {
        _uiState.update { state ->
            state.copy(
                steps = state.steps.map { step ->
                    if (step.uid == uid) transform(step) else step
                }
            )
        }
    }

    fun deleteStep(uid: String) {
        _uiState.update { state ->
            state.copy(steps = state.steps.filterNot { it.uid == uid })
        }
    }

    fun duplicateStep(uid: String) {
        _uiState.update { state ->
            val idx = state.steps.indexOfFirst { it.uid == uid }
            if (idx < 0) return@update state
            val copy = state.steps[idx].copy(uid = UUID.randomUUID().toString())
            val mutable = state.steps.toMutableList()
            mutable.add(idx + 1, copy)
            state.copy(steps = mutable)
        }
    }

    fun moveStepUp(uid: String) {
        _uiState.update { state ->
            val idx = state.steps.indexOfFirst { it.uid == uid }
            if (idx <= 0) return@update state
            val mutable = state.steps.toMutableList()
            val item = mutable.removeAt(idx)
            mutable.add(idx - 1, item)
            state.copy(steps = mutable)
        }
    }

    fun moveStepDown(uid: String) {
        _uiState.update { state ->
            val idx = state.steps.indexOfFirst { it.uid == uid }
            if (idx < 0 || idx >= state.steps.lastIndex) return@update state
            val mutable = state.steps.toMutableList()
            val item = mutable.removeAt(idx)
            mutable.add(idx + 1, item)
            state.copy(steps = mutable)
        }
    }

    fun exportJson(): String {
        val current = _uiState.value
        val stepEntities = current.steps.mapIndexed { idx, draft ->
            StepEntity(
                sortOrder = idx,
                title = draft.title.trim(),
                type = draft.type,
                x1 = draft.x1,
                y1 = draft.y1,
                x2 = draft.x2,
                y2 = draft.y2,
                durationMs = draft.durationMs,
                packageName = draft.packageName,
                textQuery = draft.textQuery,
                exactMatch = draft.exactMatch
            )
        }
        return TapFlowJsonSerializer.exportSingleTapFlow(
            name = current.name.ifBlank { "Tap Flow" },
            steps = stepEntities
        )
    }

    fun importJson(json: String): Int {
        val graphs = TapFlowJsonSerializer.importTapFlows(json)
        val first = graphs.first()
        val importedSteps = first.steps.map { step ->
            StepDraft(
                title = step.title,
                type = step.type,
                x1 = step.x1,
                y1 = step.y1,
                x2 = step.x2,
                y2 = step.y2,
                durationMs = step.durationMs,
                packageName = step.packageName,
                textQuery = step.textQuery,
                exactMatch = step.exactMatch
            )
        }
        _uiState.update { it.copy(steps = importedSteps) }
        return importedSteps.size
    }

    fun saveTapFlow(onSaved: (Long) -> Unit) {
        val current = _uiState.value
        val fallbackName = getApplication<Application>().getString(R.string.default_untitled_tap_flow)
        val cleanName = current.name.trim().ifEmpty { fallbackName }
        _uiState.update { it.copy(isSaving = true) }

        viewModelScope.launch {
            val savedId = repository.saveTapFlow(
                tapFlow = TapFlowEntity(
                    id = current.tapFlowId,
                    name = cleanName
                ),
                steps = current.steps.mapIndexed { idx, draft ->
                    StepEntity(
                        id = 0L,
                        tapFlowId = current.tapFlowId,
                        sortOrder = idx,
                        title = draft.title.trim(),
                        type = draft.type,
                        x1 = draft.x1.coerceAtLeast(0),
                        y1 = draft.y1.coerceAtLeast(0),
                        x2 = draft.x2.coerceAtLeast(0),
                        y2 = draft.y2.coerceAtLeast(0),
                        durationMs = draft.durationMs.coerceAtLeast(0L),
                        packageName = draft.packageName.trim(),
                        textQuery = draft.textQuery.trim(),
                        exactMatch = draft.exactMatch
                    )
                }
            )
            _uiState.update { it.copy(isSaving = false, tapFlowId = savedId, name = cleanName) }
            loadedTapFlowId = savedId
            onSaved(savedId)
        }
    }
}
