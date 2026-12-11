package com.example.ui.schedules

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.local.TapFlowWithSteps
import com.example.data.model.ScheduleEncoding
import com.example.service.ExecutionState
import com.example.ui.components.ActiveExecutionBanner
import com.example.ui.components.compactStepLabel
import com.example.ui.components.localizedDayShort
import com.example.ui.theme.LocalAutoposColors
import com.example.ui.theme.ShopeeOrange

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScheduleEditorScreen(
    scheduleId: Long,
    availableTapFlows: List<TapFlowWithSteps>,
    executionState: ExecutionState,
    onRunScheduleById: (Long) -> Unit,
    onStopExecution: () -> Unit,
    onGoToCreateTapFlow: () -> Unit,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    editorViewModel: ScheduleEditorViewModel = viewModel()
) {
    val context = LocalContext.current
    val autoposColors = LocalAutoposColors.current
    val uiState by editorViewModel.uiState.collectAsStateWithLifecycle()
    var showAddTimeDialog by remember { mutableStateOf(false) }
    var tapFlowMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(scheduleId) {
        editorViewModel.loadSchedule(scheduleId)
    }

    BackHandler { onBack() }

    val selectedTapFlow = availableTapFlows.firstOrNull {
        it.tapFlow.id == uiState.selectedTapFlowId
    }
    val isRunningThis = executionState.isRunning &&
        uiState.scheduleId != 0L &&
        executionState.activeScheduleId == uiState.scheduleId

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("schedule_editor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                },
                title = {
                    Text(
                        text = if (uiState.scheduleId == 0L) {
                            stringResource(R.string.new_schedule_title)
                        } else {
                            stringResource(R.string.edit_schedule_title)
                        },
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    TextButton(
                        onClick = {
                            editorViewModel.saveSchedule {
                                onShowMessage(context.getString(R.string.schedule_saved))
                                onBack()
                            }
                        },
                        enabled = !uiState.isSaving,
                        modifier = Modifier.testTag("schedule_editor_save_button")
                    ) {
                        Icon(
                            Icons.Filled.Save,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.action_save),
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ShopeeOrange,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        }
    ) { innerPadding ->
        if (uiState.isLoading) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                CircularProgressIndicator(color = ShopeeOrange)
            }
            return@Scaffold
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
            ) {
                item {
                    ActiveExecutionBanner(
                        executionState = executionState,
                        onStopClick = onStopExecution
                    )
                }

                // 1. Schedule Name + Compact Right-Aligned Test Now Button (moved into Edit)
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            OutlinedTextField(
                                value = uiState.name,
                                onValueChange = editorViewModel::updateName,
                                label = { Text(stringResource(R.string.schedule_name_label)) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("schedule_name_input")
                            )

                            Row(
                                horizontalArrangement = Arrangement.End,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (isRunningThis) {
                                    Button(
                                        onClick = onStopExecution,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.error,
                                            contentColor = Color.White
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .height(34.dp)
                                            .testTag("schedule_editor_stop_button")
                                    ) {
                                        Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = stringResource(R.string.action_stop),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                } else {
                                    Button(
                                        onClick = {
                                            editorViewModel.saveSchedule { savedId ->
                                                onRunScheduleById(savedId)
                                            }
                                        },
                                        enabled = selectedTapFlow != null && selectedTapFlow.orderedSteps.isNotEmpty() && !uiState.isSaving,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ShopeeOrange,
                                            contentColor = Color.White
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .height(34.dp)
                                            .testTag("schedule_editor_test_now_button")
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = stringResource(R.string.action_run_now),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Tap Flow Selection ONLY
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.TouchApp,
                                        contentDescription = null,
                                        tint = ShopeeOrange,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.tap_flow_section_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = autoposColors.darkOrangeText
                                    )
                                }
                                if (availableTapFlows.isEmpty()) {
                                    TextButton(onClick = onGoToCreateTapFlow) {
                                        Text(stringResource(R.string.create_tap_flow))
                                    }
                                }
                            }

                            Box(modifier = Modifier.fillMaxWidth()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = availableTapFlows.isNotEmpty()) {
                                            tapFlowMenuExpanded = true
                                        }
                                        .testTag("select_tap_flow_dropdown")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 14.dp)
                                    ) {
                                        Text(
                                            text = when {
                                                availableTapFlows.isEmpty() -> stringResource(R.string.no_tap_flows_created)
                                                selectedTapFlow != null -> "${selectedTapFlow.tapFlow.name} (${stringResource(R.string.steps_count, selectedTapFlow.orderedSteps.size)})"
                                                else -> stringResource(R.string.select_tap_flow_prompt)
                                            },
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = if (selectedTapFlow != null) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            imageVector = Icons.Filled.ArrowDropDown,
                                            contentDescription = stringResource(R.string.select_tap_flow_prompt)
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = tapFlowMenuExpanded,
                                    onDismissRequest = { tapFlowMenuExpanded = false }
                                ) {
                                    availableTapFlows.forEach { flow ->
                                        DropdownMenuItem(
                                            text = {
                                                Text("${flow.tapFlow.name} (${stringResource(R.string.steps_count, flow.orderedSteps.size)})")
                                            },
                                            onClick = {
                                                editorViewModel.selectTapFlow(flow.tapFlow.id)
                                                tapFlowMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }

                            if (selectedTapFlow != null && selectedTapFlow.orderedSteps.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    selectedTapFlow.orderedSteps.take(5).forEachIndexed { idx, step ->
                                        Surface(
                                            color = autoposColors.softOrangeChipBg,
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = "${idx + 1}. ${compactStepLabel(step)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = autoposColors.softOrangeChipText,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    if (selectedTapFlow.orderedSteps.size > 5) {
                                        Text(
                                            text = stringResource(R.string.more_steps_count, selectedTapFlow.orderedSteps.size - 5),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = autoposColors.darkOrangeText,
                                            modifier = Modifier.padding(4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Time Ranges & Days of Week
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.Schedule,
                                        contentDescription = null,
                                        tint = ShopeeOrange,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.time_ranges_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = autoposColors.darkOrangeText
                                    )
                                }
                                Button(
                                    onClick = { showAddTimeDialog = true },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ShopeeOrange,
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("schedule_add_time_button")
                                ) {
                                    Icon(
                                        Icons.Filled.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.add_time_button))
                                }
                            }

                            Text(
                                text = stringResource(R.string.time_ranges_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                uiState.timeRanges.forEach { range ->
                                    InputChip(
                                        selected = true,
                                        onClick = {
                                            if (uiState.timeRanges.size > 1) {
                                                editorViewModel.removeTimeRange(range)
                                            }
                                        },
                                        colors = InputChipDefaults.inputChipColors(
                                            selectedContainerColor = autoposColors.softOrangeChipBg,
                                            selectedLabelColor = autoposColors.softOrangeChipText,
                                            selectedTrailingIconColor = autoposColors.softOrangeChipText
                                        ),
                                        border = null,
                                        label = {
                                            Text(
                                                text = range.formatDisplay(),
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        },
                                        trailingIcon = if (uiState.timeRanges.size > 1) {
                                            {
                                                Icon(
                                                    Icons.Filled.Close,
                                                    contentDescription = range.formatDisplay(),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        } else null
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(R.string.days_of_week_title),
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(onClick = { editorViewModel.setDaysPreset(ScheduleEncoding.ALL_DAYS.toSet()) }) {
                                        Text(stringResource(R.string.preset_all_days))
                                    }
                                    TextButton(onClick = { editorViewModel.setDaysPreset(setOf(1, 2, 3, 4, 5)) }) {
                                        Text(stringResource(R.string.preset_weekdays))
                                    }
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ScheduleEncoding.ALL_DAYS.forEach { isoDay ->
                                    val selected = isoDay in uiState.daysOfWeek
                                    FilterChip(
                                        selected = selected,
                                        onClick = { editorViewModel.toggleDay(isoDay) },
                                        label = {
                                            Text(
                                                text = localizedDayShort(isoDay),
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ShopeeOrange,
                                            selectedLabelColor = Color.White,
                                            containerColor = Color.Transparent,
                                            labelColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                                        ),
                                        border = if (selected) {
                                            FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = true,
                                                selectedBorderColor = ShopeeOrange,
                                                selectedBorderWidth = 1.dp
                                            )
                                        } else {
                                            null
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddTimeDialog) {
        ManualTimeRangeDialog(
            onConfirm = { range ->
                editorViewModel.addTimeRange(range)
                showAddTimeDialog = false
            },
            onDismiss = { showAddTimeDialog = false }
        )
    }
}
