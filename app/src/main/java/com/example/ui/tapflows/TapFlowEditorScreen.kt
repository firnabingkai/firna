package com.example.ui.tapflows

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwipeUp
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.model.StepType
import com.example.service.CoordinatePickerOverlay
import com.example.service.ExecutionState
import com.example.service.FloatingTapFlowOverlay
import com.example.ui.InstalledAppInfo
import com.example.ui.components.ActiveExecutionBanner
import com.example.ui.components.StepTypeBadge
import com.example.ui.components.SystemSettingsShortcuts
import com.example.ui.theme.LocalAutoposColors
import com.example.ui.theme.ShopeeOrange

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TapFlowEditorScreen(
    tapFlowId: Long,
    executionState: ExecutionState,
    installedApps: List<InstalledAppInfo>,
    onLoadInstalledApps: () -> Unit,
    onRunSavedTapFlow: (Long) -> Unit,
    onStopExecution: () -> Unit,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    editorViewModel: TapFlowEditorViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val autoposColors = LocalAutoposColors.current
    val uiState by editorViewModel.uiState.collectAsStateWithLifecycle()

    var editingStepUid by remember { mutableStateOf<String?>(null) }
    var appPickerStepUid by remember { mutableStateOf<String?>(null) }
    var showOverlayPrompt by remember { mutableStateOf(false) }
    var launchedFloatingOverlay by remember { mutableStateOf(false) }
    var isAddStepMenuOpen by remember { mutableStateOf(false) }

    val exportFlowLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val json = editorViewModel.exportJson()
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(json.toByteArray(Charsets.UTF_8))
                } ?: error("Cannot write file")
            }.onSuccess {
                onShowMessage(context.getString(R.string.tap_flow_exported))
            }.onFailure {
                onShowMessage(context.getString(R.string.export_failed, it.message ?: ""))
            }
        }
    }

    val importFlowLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val json = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader()
                    ?.use { it.readText() }
                    ?: error("Cannot read file")
                editorViewModel.importJson(json)
            }.onSuccess { count ->
                onShowMessage(context.getString(R.string.imported_steps_count, count))
            }.onFailure {
                onShowMessage(context.getString(R.string.import_failed, it.message ?: ""))
            }
        }
    }

    LaunchedEffect(tapFlowId) {
        editorViewModel.loadTapFlow(tapFlowId)
    }

    DisposableEffect(lifecycleOwner, uiState.tapFlowId) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && launchedFloatingOverlay && uiState.tapFlowId != 0L) {
                launchedFloatingOverlay = false
                editorViewModel.loadTapFlow(uiState.tapFlowId, force = true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler { onBack() }

    val isRunningThis = executionState.isRunning &&
        uiState.tapFlowId != 0L &&
        executionState.activeTapFlowId == uiState.tapFlowId

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("tap_flow_editor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                },
                title = {
                    Text(
                        text = if (uiState.tapFlowId == 0L) {
                            stringResource(R.string.new_tap_flow_title)
                        } else {
                            stringResource(R.string.edit_tap_flow_title)
                        },
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    if (isRunningThis) {
                        TextButton(
                            onClick = onStopExecution,
                            modifier = Modifier.testTag("tap_flow_editor_stop_button")
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.action_stop), color = Color.White)
                        }
                    } else if (uiState.steps.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                editorViewModel.saveTapFlow { savedId ->
                                    onRunSavedTapFlow(savedId)
                                }
                            },
                            modifier = Modifier.testTag("tap_flow_editor_run_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.action_test), color = Color.White)
                        }
                    }

                    TextButton(
                        onClick = {
                            editorViewModel.saveTapFlow {
                                onShowMessage(context.getString(R.string.tap_flow_saved))
                                onBack()
                            }
                        },
                        enabled = !uiState.isSaving,
                        modifier = Modifier.testTag("tap_flow_editor_save_button")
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
        },
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AnimatedVisibility(
                    visible = isAddStepMenuOpen,
                    enter = fadeIn() + scaleIn(),
                    exit = fadeOut() + scaleOut()
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, ShopeeOrange.copy(alpha = 0.4f)),
                        shadowElevation = 8.dp
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(8.dp)
                        ) {
                            StepType.entries.forEach { stepType ->
                                val (label, icon) = when (stepType) {
                                    StepType.TAP -> stringResource(R.string.step_type_tap) to Icons.Filled.TouchApp
                                    StepType.WAIT -> stringResource(R.string.step_type_wait) to Icons.Filled.HourglassTop
                                    StepType.SWIPE -> stringResource(R.string.step_type_swipe) to Icons.Filled.SwipeUp
                                    StepType.CLICK_BY_TEXT -> stringResource(R.string.step_type_text) to Icons.Filled.TextFields
                                    StepType.OPEN_APP -> stringResource(R.string.step_type_app) to Icons.Filled.Apps
                                    StepType.CHECKER -> stringResource(R.string.step_type_checker) to Icons.Filled.FactCheck
                                }
                                Button(
                                    onClick = {
                                        isAddStepMenuOpen = false
                                        val created = editorViewModel.addStep(stepType)
                                        editingStepUid = created.uid
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ShopeeOrange,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .widthIn(min = 132.dp)
                                        .testTag("add_step_${stepType.name.lowercase()}")
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(text = label, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }

                FloatingActionButton(
                    onClick = { isAddStepMenuOpen = !isAddStepMenuOpen },
                    containerColor = ShopeeOrange,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("tap_flow_add_step_fab")
                ) {
                    Icon(
                        imageVector = if (isAddStepMenuOpen) Icons.Filled.Close else Icons.Filled.Add,
                        contentDescription = stringResource(R.string.add_step_fab)
                    )
                }
            }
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
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = 96.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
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

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = uiState.name,
                            onValueChange = editorViewModel::updateName,
                            label = { Text(stringResource(R.string.tap_flow_name_label)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tap_flow_name_input")
                        )
                        Button(
                            onClick = {
                                if (!FloatingTapFlowOverlay.canLaunch(context)) {
                                    showOverlayPrompt = true
                                } else {
                                    editorViewModel.saveTapFlow { savedId ->
                                        launchedFloatingOverlay = true
                                        val launched = FloatingTapFlowOverlay.launch(context, savedId)
                                        if (!launched) {
                                            launchedFloatingOverlay = false
                                            showOverlayPrompt = true
                                        }
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ShopeeOrange,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tap_flow_editor_float_button")
                        ) {
                            Icon(
                                Icons.Filled.PictureInPictureAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.float_tap_flow_on_screen))
                        }
                    }
                }

                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.workflow_steps_header, uiState.steps.size),
                            style = MaterialTheme.typography.titleMedium,
                            color = autoposColors.darkOrangeText
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = {
                                    importFlowLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ShopeeOrange,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("import_tap_flow_button")
                            ) {
                                Icon(
                                    Icons.Filled.FileUpload,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.action_import_short))
                            }
                            Button(
                                onClick = {
                                    val safeName = uiState.name
                                        .lowercase()
                                        .replace(Regex("[^a-z0-9]+"), "_")
                                        .trim('_')
                                        .ifEmpty { "flow" }
                                    exportFlowLauncher.launch("autopos_flow_$safeName.json")
                                },
                                enabled = uiState.steps.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ShopeeOrange,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("export_tap_flow_button")
                            ) {
                                Icon(
                                    Icons.Filled.FileDownload,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.action_export))
                            }
                        }
                    }
                }

                if (uiState.steps.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.empty_steps_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                } else {
                    itemsIndexed(uiState.steps, key = { _, step -> step.uid }) { index, step ->
                        StepRow(
                            index = index,
                            totalCount = uiState.steps.size,
                            step = step,
                            onEdit = { editingStepUid = step.uid },
                            onDuplicate = { editorViewModel.duplicateStep(step.uid) },
                            onMoveUp = { editorViewModel.moveStepUp(step.uid) },
                            onMoveDown = { editorViewModel.moveStepDown(step.uid) },
                            onDelete = { editorViewModel.deleteStep(step.uid) }
                        )
                        if (index < uiState.steps.lastIndex) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = autoposColors.subtleDivider
                            )
                        }
                    }
                }
            }
        }
    }

    val activeStep = editingStepUid?.let { uid -> uiState.steps.firstOrNull { it.uid == uid } }
    if (activeStep != null) {
        StepEditDialog(
            step = activeStep,
            onDismiss = { editingStepUid = null },
            onSave = { updated ->
                editorViewModel.updateStep(updated.uid) { updated }
                editingStepUid = null
            },
            onPickCoordinate = { targetLabel, currentDraft, isEndPoint ->
                editorViewModel.updateStep(currentDraft.uid) { currentDraft }
                if (!CoordinatePickerOverlay.canLaunchOverlay(context)) {
                    showOverlayPrompt = true
                } else {
                    val launched = CoordinatePickerOverlay.launch(
                        context = context,
                        targetLabel = targetLabel,
                        onPicked = { pickedX, pickedY ->
                            editorViewModel.updateStep(currentDraft.uid) { latest ->
                                if (isEndPoint) {
                                    latest.copy(x2 = pickedX, y2 = pickedY)
                                } else {
                                    latest.copy(x1 = pickedX, y1 = pickedY)
                                }
                            }
                            onShowMessage(context.getString(R.string.picked_coordinate, pickedX, pickedY))
                        }
                    )
                    if (!launched) {
                        showOverlayPrompt = true
                    }
                }
            },
            onOpenAppPicker = { currentDraft ->
                editorViewModel.updateStep(currentDraft.uid) { currentDraft }
                onLoadInstalledApps()
                appPickerStepUid = currentDraft.uid
            }
        )
    }

    val targetAppStepUid = appPickerStepUid
    if (targetAppStepUid != null) {
        InstalledAppPickerDialog(
            apps = installedApps,
            onSelectApp = { pkg ->
                editorViewModel.updateStep(targetAppStepUid) { it.copy(packageName = pkg) }
                appPickerStepUid = null
            },
            onDismiss = { appPickerStepUid = null }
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

@Composable
private fun StepRow(
    index: Int,
    totalCount: Int,
    step: StepDraft,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit
) {
    val autoposColors = LocalAutoposColors.current
    val detailText = when (step.type) {
        StepType.TAP -> "X: ${step.x1}, Y: ${step.y1}"
        StepType.WAIT -> {
            val secStr = String.format(java.util.Locale.US, "%.1f", step.durationMs / 1000.0)
            "$secStr ${stringResource(R.string.unit_second)}"
        }
        StepType.SWIPE -> "(${step.x1}, ${step.y1}) → (${step.x2}, ${step.y2}) • ${step.durationMs} ms"
        StepType.OPEN_APP -> step.packageName.ifBlank { stringResource(R.string.no_package_selected) }
        StepType.CLICK_BY_TEXT,
        StepType.CHECKER -> {
            val mode = if (step.exactMatch) {
                stringResource(R.string.match_exact)
            } else {
                stringResource(R.string.match_contains)
            }
            val q = step.textQuery.ifBlank { stringResource(R.string.no_text_set) }
            "\"$q\" ($mode)"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .padding(vertical = 8.dp)
            .testTag("step_card_$index")
    ) {
        if (step.title.isNotBlank()) {
            Text(
                text = "${index + 1}. ${step.title}",
                style = MaterialTheme.typography.titleMedium,
                color = autoposColors.darkOrangeText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (step.title.isBlank()) {
                Text(
                    text = "#${index + 1}",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = autoposColors.darkOrangeText
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            StepTypeBadge(type = step.type)
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = detailText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(
                onClick = onMoveUp,
                enabled = index > 0,
                modifier = Modifier.testTag("step_move_up_$index")
            ) {
                Icon(Icons.Filled.ArrowUpward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = onMoveDown,
                enabled = index < totalCount - 1,
                modifier = Modifier.testTag("step_move_down_$index")
            ) {
                Icon(Icons.Filled.ArrowDownward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = onDuplicate,
                modifier = Modifier.testTag("step_duplicate_$index")
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.action_duplicate), modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = onEdit,
                modifier = Modifier.testTag("step_edit_$index")
            ) {
                Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.action_edit), modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("step_delete_$index")
            ) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
