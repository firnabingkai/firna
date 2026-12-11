package com.example.ui.schedules

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.ExecutionLogEntity
import com.example.data.local.ScheduleWithDetails
import com.example.data.model.ExecutionResult
import com.example.data.model.ScheduleEncoding
import com.example.service.ExecutionState
import com.example.ui.SystemStatus
import com.example.ui.components.ActiveExecutionBanner
import com.example.ui.components.AutoposAppHeader
import com.example.ui.components.SystemSettingsShortcuts
import com.example.ui.components.formatNextScheduleTime
import com.example.ui.components.localizedDaysSummary
import com.example.ui.theme.ArchivoBlackDisplay
import com.example.ui.theme.LocalAutoposColors
import com.example.ui.theme.ShopeeOrange

@Composable
fun SchedulesScreen(
    schedules: List<ScheduleWithDetails>,
    latestLogByScheduleId: Map<Long, ExecutionLogEntity>,
    executionState: ExecutionState,
    systemStatus: SystemStatus,
    onCreateSchedule: () -> Unit,
    onEditSchedule: (Long) -> Unit,
    onStopExecution: () -> Unit,
    onToggleScheduleEnabled: (Long, Boolean) -> Unit,
    onDuplicateSchedule: (Long) -> Unit,
    onDeleteSchedule: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val autoposColors = LocalAutoposColors.current
    var pendingDelete by remember { mutableStateOf<ScheduleWithDetails?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = onCreateSchedule,
                containerColor = ShopeeOrange,
                contentColor = Color.White,
                modifier = Modifier.testTag("new_schedule_fab")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.action_new_schedule)
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
            ) {
                AutoposAppHeader()

                ActiveExecutionBanner(
                    executionState = executionState,
                    onStopClick = onStopExecution
                )

                if (!systemStatus.accessibilityEnabled) {
                    Surface(
                        color = autoposColors.softOrangeChipBg,
                        border = BorderStroke(1.dp, ShopeeOrange.copy(alpha = 0.4f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WarningAmber,
                                contentDescription = null,
                                tint = ShopeeOrange
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.banner_enable_accessibility),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = { SystemSettingsShortcuts.openAccessibilitySettings(context) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ShopeeOrange,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("banner_enable_accessibility")
                            ) {
                                Text(stringResource(R.string.action_enable))
                            }
                        }
                    }
                }

                if (schedules.isEmpty()) {
                    EmptySchedulesState()
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 96.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(schedules, key = { _, it -> it.schedule.id }) { index, item ->
                            ScheduleListItem(
                                item = item,
                                latestLog = latestLogByScheduleId[item.schedule.id],
                                onEdit = { onEditSchedule(item.schedule.id) },
                                onToggleEnabled = { enabled ->
                                    onToggleScheduleEnabled(item.schedule.id, enabled)
                                },
                                onDuplicate = { onDuplicateSchedule(item.schedule.id) },
                                onDelete = { pendingDelete = item }
                            )
                            if (index < schedules.lastIndex) {
                                HorizontalDivider(
                                    thickness = 1.dp,
                                    color = autoposColors.subtleDivider,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.delete_schedule_title)) },
            text = { Text(stringResource(R.string.delete_schedule_message, target.schedule.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSchedule(target.schedule.id)
                        pendingDelete = null
                    }
                ) {
                    Text(
                        stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleListItem(
    item: ScheduleWithDetails,
    latestLog: ExecutionLogEntity?,
    onEdit: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val autoposColors = LocalAutoposColors.current
    var menuExpanded by remember { mutableStateOf(false) }
    val sched = item.schedule
    val flow = item.tapFlowWithSteps
    val ranges = ScheduleEncoding.parseTimeRanges(sched.timeRangesCsv)
    val days = ScheduleEncoding.parseDays(sched.daysCsv)
    val daysSummary = localizedDaysSummary(days)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("schedule_item_${sched.id}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = sched.name,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = ArchivoBlackDisplay,
                        fontWeight = FontWeight.Black,
                        fontSize = 18.5.sp,
                        lineHeight = 23.sp
                    ),
                    color = autoposColors.darkOrangeText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val nextStatus = if (sched.isEnabled && sched.nextTriggerAtMillis != null) {
                    stringResource(R.string.next_trigger_prefix, formatNextScheduleTime(sched.nextTriggerAtMillis))
                } else if (!sched.isEnabled) {
                    stringResource(R.string.status_off)
                } else {
                    null
                }
                if (nextStatus != null || latestLog != null) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (nextStatus != null) {
                            Text(
                                text = nextStatus,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                        if (latestLog != null) {
                            val (statusText, bgColor, fgColor) = when (latestLog.result) {
                                ExecutionResult.SUCCESS -> Triple(
                                    stringResource(R.string.result_success),
                                    autoposColors.successBg,
                                    autoposColors.successText
                                )
                                ExecutionResult.STOPPED -> Triple(
                                    stringResource(R.string.result_stopped),
                                    autoposColors.warningBg,
                                    autoposColors.warningText
                                )
                                ExecutionResult.FAILED -> Triple(
                                    stringResource(R.string.result_failed),
                                    MaterialTheme.colorScheme.errorContainer,
                                    autoposColors.errorText
                                )
                            }
                            Surface(
                                color = bgColor,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = fgColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            // External Schedule On/Off Toggle
            Switch(
                checked = sched.isEnabled,
                onCheckedChange = onToggleEnabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = ShopeeOrange,
                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                    uncheckedBorderColor = MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier.testTag("schedule_switch_${sched.id}")
            )

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("schedule_menu_${sched.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.more_schedule_actions),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_edit)) },
                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onEdit()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_duplicate)) },
                        leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onDuplicate()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_delete)) },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        }
                    )
                }
            }
        }

        // Time Ranges (individual light-orange chip per range) & Day chip (light-orange background)
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (ranges.isEmpty()) {
                Surface(
                    color = autoposColors.softOrangeChipBg,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.no_time_ranges),
                        style = MaterialTheme.typography.labelMedium,
                        color = autoposColors.softOrangeChipText,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            } else {
                ranges.forEach { range ->
                    Surface(
                        color = autoposColors.softOrangeChipBg,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = range.formatDisplay(),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = autoposColors.softOrangeChipText,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Surface(
                color = autoposColors.softOrangeChipBg,
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = daysSummary,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = autoposColors.softOrangeChipText,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }

        // Show ONLY the selected Tap Flow title (no step list)
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Filled.TouchApp,
                contentDescription = null,
                tint = ShopeeOrange,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (flow != null) {
                    stringResource(R.string.tap_flow_label_prefix, flow.tapFlow.name)
                } else {
                    stringResource(R.string.no_tap_flow_selected)
                },
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EmptySchedulesState() {
    val autoposColors = LocalAutoposColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp)
    ) {
        Text(
            text = stringResource(R.string.empty_schedules_title),
            style = MaterialTheme.typography.titleLarge,
            color = autoposColors.darkOrangeText,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.empty_schedules_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
