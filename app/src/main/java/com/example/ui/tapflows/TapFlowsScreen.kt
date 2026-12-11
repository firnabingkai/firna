package com.example.ui.tapflows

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
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TouchApp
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.TapFlowWithSteps
import com.example.service.ExecutionState
import com.example.service.FloatingTapFlowOverlay
import com.example.ui.components.ActiveExecutionBanner
import com.example.ui.components.AutoposAppHeader
import com.example.ui.components.SystemSettingsShortcuts
import com.example.ui.components.stepDisplayTitle
import com.example.ui.theme.ArchivoBlackDisplay
import com.example.ui.theme.LocalAutoposColors
import com.example.ui.theme.ShopeeOrange

@Composable
fun TapFlowsScreen(
    tapFlows: List<TapFlowWithSteps>,
    executionState: ExecutionState,
    onCreateTapFlow: () -> Unit,
    onEditTapFlow: (Long) -> Unit,
    onRunTapFlow: (TapFlowWithSteps) -> Unit,
    onStopExecution: () -> Unit,
    onDuplicateTapFlow: (Long) -> Unit,
    onDeleteTapFlow: (Long) -> Unit,
    onImportJson: () -> Unit,
    onExportAllJson: () -> Unit,
    onExportSingleJson: (TapFlowWithSteps) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val autoposColors = LocalAutoposColors.current
    var pendingDelete by remember { mutableStateOf<TapFlowWithSteps?>(null) }
    var showOverlayPrompt by remember { mutableStateOf(false) }

    fun launchFloating(flowId: Long) {
        if (!FloatingTapFlowOverlay.canLaunch(context)) {
            showOverlayPrompt = true
        } else {
            val ok = FloatingTapFlowOverlay.launch(context, flowId)
            if (!ok) showOverlayPrompt = true
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = onCreateTapFlow,
                containerColor = ShopeeOrange,
                contentColor = Color.White,
                modifier = Modifier.testTag("new_tap_flow_fab")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.action_new_tap_flow)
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
                AutoposAppHeader(
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { launchFloating(0L) },
                                modifier = Modifier.testTag("launch_floating_tap_flow_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PictureInPictureAlt,
                                    contentDescription = stringResource(R.string.launch_floating_tap_flow),
                                    tint = Color.White
                                )
                            }
                            IconButton(
                                onClick = onImportJson,
                                modifier = Modifier.testTag("import_tap_flows_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FileUpload,
                                    contentDescription = stringResource(R.string.action_import)
                                )
                            }
                            IconButton(
                                onClick = onExportAllJson,
                                enabled = tapFlows.isNotEmpty(),
                                modifier = Modifier.testTag("export_all_tap_flows_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FileDownload,
                                    contentDescription = stringResource(R.string.action_export_all)
                                )
                            }
                        }
                    }
                )

                ActiveExecutionBanner(
                    executionState = executionState,
                    onStopClick = onStopExecution
                )

                if (tapFlows.isEmpty()) {
                    EmptyTapFlowsState()
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 96.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(tapFlows, key = { _, it -> it.tapFlow.id }) { index, item ->
                            val isRunningThis = executionState.isRunning &&
                                executionState.activeScheduleId == null &&
                                executionState.activeTapFlowId == item.tapFlow.id
                            TapFlowListItem(
                                item = item,
                                isRunningThis = isRunningThis,
                                onEdit = { onEditTapFlow(item.tapFlow.id) },
                                onFloat = { launchFloating(item.tapFlow.id) },
                                onRun = { onRunTapFlow(item) },
                                onStop = onStopExecution,
                                onDuplicate = { onDuplicateTapFlow(item.tapFlow.id) },
                                onExport = { onExportSingleJson(item) },
                                onDelete = { pendingDelete = item }
                            )
                            if (index < tapFlows.lastIndex) {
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
            title = { Text(stringResource(R.string.delete_tap_flow_title)) },
            text = { Text(stringResource(R.string.delete_tap_flow_message, target.tapFlow.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteTapFlow(target.tapFlow.id)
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

    if (showOverlayPrompt) {
        OverlayPermissionPromptDialog(
            onOpenOverlaySettings = {
                showOverlayPrompt = false
                SystemSettingsShortcuts.openOverlaySettings(context)
            },
            onOpenAccessibilitySettings = {
                showOverlayPrompt = false
                SystemSettingsShortcuts.openAccessibilitySettings(context)
            },
            onDismiss = { showOverlayPrompt = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TapFlowListItem(
    item: TapFlowWithSteps,
    isRunningThis: Boolean,
    onEdit: () -> Unit,
    onFloat: () -> Unit,
    onRun: () -> Unit,
    onStop: () -> Unit,
    onDuplicate: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val autoposColors = LocalAutoposColors.current
    var menuExpanded by remember { mutableStateOf(false) }
    val steps = item.orderedSteps

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("tap_flow_card_${item.tapFlow.id}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.tapFlow.name,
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
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.workflow_steps_count, steps.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("tap_flow_menu_${item.tapFlow.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.more_tap_flow_actions),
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
                        text = { Text(stringResource(R.string.action_float_panel)) },
                        leadingIcon = { Icon(Icons.Filled.PictureInPictureAlt, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onFloat()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_export)) },
                        leadingIcon = { Icon(Icons.Filled.FileDownload, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onExport()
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

        if (steps.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                steps.take(5).forEachIndexed { idx, step ->
                    Surface(
                        color = autoposColors.softOrangeChipBg,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "${idx + 1}. ${stepDisplayTitle(context, step)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = autoposColors.softOrangeChipText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                if (steps.size > 5) {
                    Surface(
                        color = autoposColors.softOrangeChipBg,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.more_steps_count, steps.size - 5),
                            style = MaterialTheme.typography.labelMedium,
                            color = autoposColors.softOrangeChipText,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Smaller Test Now button placed on the right side (no Edit/Float buttons on row)
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.End,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isRunningThis) {
                Button(
                    onClick = onStop,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("stop_tap_flow_button_${item.tapFlow.id}")
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.action_stop),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }
            } else {
                Button(
                    onClick = onRun,
                    enabled = steps.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ShopeeOrange,
                        contentColor = Color.White,
                        disabledContainerColor = ShopeeOrange.copy(alpha = 0.35f),
                        disabledContentColor = Color.White.copy(alpha = 0.7f)
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("run_tap_flow_button_${item.tapFlow.id}")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.action_run_now),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyTapFlowsState() {
    val autoposColors = LocalAutoposColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.TouchApp,
            contentDescription = null,
            tint = ShopeeOrange,
            modifier = Modifier.size(52.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.empty_tap_flows_title),
            style = MaterialTheme.typography.titleLarge,
            color = autoposColors.darkOrangeText,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.empty_tap_flows_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
