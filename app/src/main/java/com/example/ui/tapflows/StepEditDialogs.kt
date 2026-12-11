package com.example.ui.tapflows

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.StepType
import com.example.ui.InstalledAppInfo
import com.example.ui.theme.ShopeeOrange

@Composable
fun StepEditDialog(
    step: StepDraft,
    onDismiss: () -> Unit,
    onSave: (StepDraft) -> Unit,
    onPickCoordinate: (targetLabel: String, currentDraft: StepDraft, isEndPoint: Boolean) -> Unit,
    onOpenAppPicker: (currentDraft: StepDraft) -> Unit
) {
    var titleText by remember(step.uid) { mutableStateOf(step.title) }
    var x1Text by remember(step.uid) { mutableStateOf(step.x1.toString()) }
    var y1Text by remember(step.uid) { mutableStateOf(step.y1.toString()) }
    var x2Text by remember(step.uid) { mutableStateOf(step.x2.toString()) }
    var y2Text by remember(step.uid) { mutableStateOf(step.y2.toString()) }
    var durationText by remember(step.uid) { mutableStateOf(step.durationMs.toString()) }
    var waitSecondsText by remember(step.uid) {
        mutableStateOf(String.format(java.util.Locale.US, "%.1f", step.durationMs.coerceAtLeast(100L) / 1000.0))
    }
    var packageText by remember(step.uid) { mutableStateOf(step.packageName) }
    var textQuery by remember(step.uid) { mutableStateOf(step.textQuery) }
    var exactMatch by remember(step.uid) { mutableStateOf(step.exactMatch) }

    LaunchedEffect(step.x1, step.y1, step.x2, step.y2, step.packageName) {
        x1Text = step.x1.toString()
        y1Text = step.y1.toString()
        x2Text = step.x2.toString()
        y2Text = step.y2.toString()
        if (step.packageName.isNotEmpty()) {
            packageText = step.packageName
        }
    }

    fun buildCurrentDraft(): StepDraft {
        val resolvedDurationMs = if (step.type == StepType.WAIT) {
            ((waitSecondsText.replace(',', '.').toDoubleOrNull() ?: (step.durationMs / 1000.0)) * 1000.0)
                .toLong()
                .coerceAtLeast(50L)
        } else {
            durationText.toLongOrNull()?.coerceAtLeast(0L) ?: step.durationMs
        }
        return step.copy(
            title = if (step.type == StepType.WAIT) "" else titleText.trim(),
            x1 = x1Text.toIntOrNull()?.coerceAtLeast(0) ?: step.x1,
            y1 = y1Text.toIntOrNull()?.coerceAtLeast(0) ?: step.y1,
            x2 = x2Text.toIntOrNull()?.coerceAtLeast(0) ?: step.x2,
            y2 = y2Text.toIntOrNull()?.coerceAtLeast(0) ?: step.y2,
            durationMs = resolvedDurationMs,
            packageName = packageText.trim(),
            textQuery = textQuery.trim(),
            exactMatch = exactMatch
        )
    }

    val pickTapLabel = stringResource(R.string.badge_tap)
    val pickSwipeStartLabel = stringResource(R.string.swipe_start_point)
    val pickSwipeEndLabel = stringResource(R.string.swipe_end_point)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when (step.type) {
                    StepType.TAP -> stringResource(R.string.edit_step_tap)
                    StepType.WAIT -> stringResource(R.string.edit_step_wait)
                    StepType.SWIPE -> stringResource(R.string.edit_step_swipe)
                    StepType.OPEN_APP -> stringResource(R.string.edit_step_open_app)
                    StepType.CLICK_BY_TEXT -> stringResource(R.string.edit_step_click_text)
                    StepType.CHECKER -> stringResource(R.string.edit_step_checker)
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (step.type != StepType.WAIT) {
                    OutlinedTextField(
                        value = titleText,
                        onValueChange = { titleText = it },
                        label = { Text(stringResource(R.string.step_title_label)) },
                        placeholder = { Text(stringResource(R.string.step_title_placeholder)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("step_input_title")
                    )
                }
                when (step.type) {
                    StepType.TAP -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = x1Text,
                                onValueChange = { x1Text = it.filter(Char::isDigit) },
                                label = { Text("X") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("step_input_x1")
                            )
                            OutlinedTextField(
                                value = y1Text,
                                onValueChange = { y1Text = it.filter(Char::isDigit) },
                                label = { Text("Y") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("step_input_y1")
                            )
                        }
                        OutlinedButton(
                            onClick = { onPickCoordinate("$pickTapLabel (X, Y)", buildCurrentDraft(), false) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pick_coordinate_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MyLocation,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.pick_coordinate_screen))
                        }
                    }

                    StepType.WAIT -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = waitSecondsText,
                                onValueChange = { input ->
                                    waitSecondsText = input.filter { it.isDigit() || it == '.' || it == ',' }
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("step_input_wait_ms")
                            )
                            Text(
                                text = stringResource(R.string.unit_second),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    StepType.SWIPE -> {
                        Text(
                            stringResource(R.string.swipe_start_point),
                            style = MaterialTheme.typography.labelLarge
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = x1Text,
                                onValueChange = { x1Text = it.filter(Char::isDigit) },
                                label = { Text("X1") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("step_input_x1")
                            )
                            OutlinedTextField(
                                value = y1Text,
                                onValueChange = { y1Text = it.filter(Char::isDigit) },
                                label = { Text("Y1") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("step_input_y1")
                            )
                        }
                        OutlinedButton(
                            onClick = { onPickCoordinate(pickSwipeStartLabel, buildCurrentDraft(), false) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pick_start_coordinate_button")
                        ) {
                            Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.pick_start_coordinate))
                        }

                        Text(
                            stringResource(R.string.swipe_end_point),
                            style = MaterialTheme.typography.labelLarge
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = x2Text,
                                onValueChange = { x2Text = it.filter(Char::isDigit) },
                                label = { Text("X2") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("step_input_x2")
                            )
                            OutlinedTextField(
                                value = y2Text,
                                onValueChange = { y2Text = it.filter(Char::isDigit) },
                                label = { Text("Y2") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("step_input_y2")
                            )
                        }
                        OutlinedButton(
                            onClick = { onPickCoordinate(pickSwipeEndLabel, buildCurrentDraft(), true) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pick_end_coordinate_button")
                        ) {
                            Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.pick_end_coordinate))
                        }

                        OutlinedTextField(
                            value = durationText,
                            onValueChange = { durationText = it.filter(Char::isDigit) },
                            label = { Text(stringResource(R.string.swipe_duration_ms)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("step_input_swipe_duration")
                        )
                    }

                    StepType.OPEN_APP -> {
                        OutlinedTextField(
                            value = packageText,
                            onValueChange = { packageText = it },
                            label = { Text(stringResource(R.string.app_package_name)) },
                            placeholder = { Text("com.example.app") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("step_input_package")
                        )
                        OutlinedButton(
                            onClick = { onOpenAppPicker(buildCurrentDraft()) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("choose_installed_app_button")
                        ) {
                            Icon(Icons.Filled.Apps, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.choose_installed_app))
                        }
                    }

                    StepType.CLICK_BY_TEXT,
                    StepType.CHECKER -> {
                        OutlinedTextField(
                            value = textQuery,
                            onValueChange = { textQuery = it },
                            label = {
                                Text(
                                    stringResource(
                                        if (step.type == StepType.CHECKER) {
                                            R.string.checker_text_label
                                        } else {
                                            R.string.visible_text_label
                                        }
                                    )
                                )
                            },
                            placeholder = { Text(stringResource(R.string.visible_text_placeholder)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("step_input_text_query")
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.exact_text_match),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = stringResource(R.string.exact_text_match_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = exactMatch,
                                onCheckedChange = { exactMatch = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = ShopeeOrange
                                ),
                                modifier = Modifier.testTag("step_input_exact_match")
                            )
                        }
                        if (step.type == StepType.CHECKER) {
                            Text(
                                text = stringResource(R.string.checker_step_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(buildCurrentDraft()) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ShopeeOrange,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("step_dialog_save_button")
            ) {
                Text(stringResource(R.string.action_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun InstalledAppPickerDialog(
    apps: List<InstalledAppInfo>,
    onSelectApp: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) apps else apps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.choose_app_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    placeholder = { Text(stringResource(R.string.search_app_placeholder)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        ListItem(
                            headlineContent = { Text(app.label) },
                            supportingContent = {
                                Text(
                                    app.packageName,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.clickable { onSelectApp(app.packageName) }
                        )
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}

@Composable
fun OverlayPermissionPromptDialog(
    onOpenOverlaySettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.overlay_prompt_title)) },
        text = {
            Text(stringResource(R.string.overlay_prompt_message))
        },
        confirmButton = {
            Button(
                onClick = onOpenOverlaySettings,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ShopeeOrange,
                    contentColor = Color.White
                )
            ) {
                Text(stringResource(R.string.allow_overlay))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onOpenAccessibilitySettings) {
                    Text(stringResource(R.string.accessibility_label))
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        }
    )
}
