package com.example.ui.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AppSettings
import com.example.service.ExecutionState
import com.example.ui.SystemStatus
import com.example.ui.components.ActiveExecutionBanner
import com.example.ui.components.AutoposAppHeader
import com.example.ui.components.SystemSettingsShortcuts
import com.example.ui.theme.LocalAutoposColors
import com.example.ui.theme.ShopeeOrange

@Composable
fun SettingsScreen(
    systemStatus: SystemStatus,
    checkerTimeoutMs: Long,
    autoDisableEnabled: Boolean,
    autoDisableThreshold: Int,
    telegramEnabled: Boolean,
    executionState: ExecutionState,
    onUpdateCheckerTimeoutMs: (Long) -> Unit,
    onUpdateAutoDisableEnabled: (Boolean) -> Unit,
    onUpdateAutoDisableThreshold: (Int) -> Unit,
    onOpenTelegramSettings: () -> Unit,
    onStopExecution: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val autoposColors = LocalAutoposColors.current
    var showCheckerTimeoutDialog by remember { mutableStateOf(false) }
    var showAutoDisableDialog by remember { mutableStateOf(false) }

    val formattedDuration = if (checkerTimeoutMs % 1000L == 0L) {
        stringResource(R.string.duration_seconds_int, (checkerTimeoutMs / 1000L).toInt())
    } else {
        stringResource(R.string.duration_seconds_dec, checkerTimeoutMs / 1000f)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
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

                LazyColumn(
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        MinimalSettingRow(
                            title = stringResource(R.string.settings_checker_timeout_title),
                            description = stringResource(R.string.settings_checker_timeout_desc),
                            icon = Icons.Filled.Timer,
                            badgeBg = autoposColors.softOrangeChipBg,
                            badgeTextColor = autoposColors.softOrangeChipText,
                            statusLabel = formattedDuration,
                            testTag = "settings_checker_timeout_button",
                            onClick = { showCheckerTimeoutDialog = true }
                        )
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = autoposColors.subtleDivider,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }

                    item {
                        AutoDisableSettingRow(
                            enabled = autoDisableEnabled,
                            threshold = autoDisableThreshold,
                            onToggleEnabled = onUpdateAutoDisableEnabled,
                            onEditClick = { showAutoDisableDialog = true }
                        )
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = autoposColors.subtleDivider,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }

                    item {
                        MinimalSettingRow(
                            title = stringResource(R.string.settings_telegram_title),
                            description = stringResource(R.string.settings_telegram_desc),
                            icon = Icons.AutoMirrored.Filled.Send,
                            badgeBg = if (telegramEnabled) autoposColors.successBg else MaterialTheme.colorScheme.surfaceVariant,
                            badgeTextColor = if (telegramEnabled) autoposColors.successText else MaterialTheme.colorScheme.onSurfaceVariant,
                            statusLabel = stringResource(
                                if (telegramEnabled) R.string.status_enabled else R.string.status_disabled
                            ),
                            testTag = "settings_telegram_button",
                            onClick = onOpenTelegramSettings
                        )
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = autoposColors.subtleDivider,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }

                    item {
                        MinimalSettingRow(
                            title = stringResource(R.string.settings_accessibility_title),
                            description = stringResource(R.string.settings_accessibility_desc),
                            icon = Icons.Filled.AccessibilityNew,
                            badgeBg = if (systemStatus.accessibilityEnabled) autoposColors.successBg else autoposColors.warningBg,
                            badgeTextColor = if (systemStatus.accessibilityEnabled) autoposColors.successText else autoposColors.warningText,
                            statusLabel = stringResource(
                                if (systemStatus.accessibilityEnabled) R.string.status_enabled else R.string.status_disabled
                            ),
                            testTag = "settings_accessibility_button",
                            onClick = { SystemSettingsShortcuts.openAccessibilitySettings(context) }
                        )
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = autoposColors.subtleDivider,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }

                    item {
                        val exactAlarmNote = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            stringResource(R.string.settings_exact_alarm_desc_s)
                        } else {
                            stringResource(R.string.settings_exact_alarm_desc_old)
                        }
                        MinimalSettingRow(
                            title = stringResource(R.string.settings_exact_alarm_title),
                            description = exactAlarmNote,
                            icon = Icons.Filled.Alarm,
                            badgeBg = if (systemStatus.exactAlarmAllowed) autoposColors.successBg else autoposColors.warningBg,
                            badgeTextColor = if (systemStatus.exactAlarmAllowed) autoposColors.successText else autoposColors.warningText,
                            statusLabel = stringResource(
                                if (systemStatus.exactAlarmAllowed) R.string.status_allowed else R.string.status_required
                            ),
                            testTag = "settings_exact_alarm_button",
                            onClick = { SystemSettingsShortcuts.openExactAlarmSettings(context) }
                        )
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = autoposColors.subtleDivider,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }

                    item {
                        MinimalSettingRow(
                            title = stringResource(R.string.settings_battery_title),
                            description = stringResource(R.string.settings_battery_desc),
                            icon = Icons.Filled.BatteryChargingFull,
                            badgeBg = if (systemStatus.batteryOptimizationIgnored) autoposColors.successBg else autoposColors.warningBg,
                            badgeTextColor = if (systemStatus.batteryOptimizationIgnored) autoposColors.successText else autoposColors.warningText,
                            statusLabel = stringResource(
                                if (systemStatus.batteryOptimizationIgnored) R.string.status_unrestricted else R.string.status_optimized
                            ),
                            testTag = "settings_battery_button",
                            onClick = { SystemSettingsShortcuts.openBatteryOptimizationSettings(context) }
                        )
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = autoposColors.subtleDivider,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }

                    item {
                        MinimalSettingRow(
                            title = stringResource(R.string.settings_overlay_title),
                            description = stringResource(R.string.settings_overlay_desc),
                            icon = Icons.Filled.Layers,
                            badgeBg = if (systemStatus.overlayAllowed) autoposColors.successBg else autoposColors.warningBg,
                            badgeTextColor = if (systemStatus.overlayAllowed) autoposColors.successText else autoposColors.warningText,
                            statusLabel = stringResource(
                                if (systemStatus.overlayAllowed) R.string.status_allowed else R.string.status_optional
                            ),
                            testTag = "settings_overlay_button",
                            onClick = { SystemSettingsShortcuts.openOverlaySettings(context) }
                        )
                    }
                }
            }
        }
    }

    if (showCheckerTimeoutDialog) {
        CheckerTimeoutDialog(
            initialTimeoutMs = checkerTimeoutMs,
            onDismiss = { showCheckerTimeoutDialog = false },
            onSave = { updatedMs ->
                onUpdateCheckerTimeoutMs(updatedMs)
                showCheckerTimeoutDialog = false
            }
        )
    }

    if (showAutoDisableDialog) {
        AutoDisableFailureDialog(
            initialEnabled = autoDisableEnabled,
            initialThreshold = autoDisableThreshold,
            onDismiss = { showAutoDisableDialog = false },
            onSave = { enabled, threshold ->
                onUpdateAutoDisableEnabled(enabled)
                onUpdateAutoDisableThreshold(threshold)
                showAutoDisableDialog = false
            }
        )
    }
}

@Composable
private fun CheckerTimeoutDialog(
    initialTimeoutMs: Long,
    onDismiss: () -> Unit,
    onSave: (Long) -> Unit
) {
    val initialSec = String.format(java.util.Locale.US, "%.1f", initialTimeoutMs / 1000.0)
    var secText by remember(initialTimeoutMs) { mutableStateOf(initialSec) }
    val parsedMs = ((secText.replace(',', '.').toDoubleOrNull() ?: (initialTimeoutMs / 1000.0)) * 1000.0)
        .toLong()
        .coerceIn(AppSettings.MIN_CHECKER_TIMEOUT_MS, AppSettings.MAX_CHECKER_TIMEOUT_MS)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_checker_timeout_title)) },
        text = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = secText,
                    onValueChange = { input ->
                        secText = input.filter { it.isDigit() || it == '.' || it == ',' }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("checker_timeout_input")
                )
                Text(
                    text = stringResource(R.string.unit_second),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(parsedMs) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ShopeeOrange,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("checker_timeout_save_button")
            ) {
                Text(stringResource(R.string.action_save))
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
private fun AutoDisableFailureDialog(
    initialEnabled: Boolean,
    initialThreshold: Int,
    onDismiss: () -> Unit,
    onSave: (Boolean, Int) -> Unit
) {
    var enabledState by remember(initialEnabled) { mutableStateOf(initialEnabled) }
    var countText by remember(initialThreshold) { mutableStateOf(initialThreshold.toString()) }
    val parsedThreshold = (countText.toIntOrNull() ?: initialThreshold)
        .coerceIn(AppSettings.MIN_AUTO_DISABLE_THRESHOLD, AppSettings.MAX_AUTO_DISABLE_THRESHOLD)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_auto_disable_title)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.auto_disable_switch_label),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Switch(
                        checked = enabledState,
                        onCheckedChange = { enabledState = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = ShopeeOrange,
                            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                            uncheckedBorderColor = MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier.testTag("auto_disable_dialog_switch")
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = countText,
                        onValueChange = { input ->
                            countText = input.filter(Char::isDigit).take(2)
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("auto_disable_threshold_input")
                    )
                    Text(
                        text = stringResource(R.string.unit_failures),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(enabledState, parsedThreshold) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ShopeeOrange,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("auto_disable_save_button")
            ) {
                Text(stringResource(R.string.action_save))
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
private fun AutoDisableSettingRow(
    enabled: Boolean,
    threshold: Int,
    onToggleEnabled: (Boolean) -> Unit,
    onEditClick: () -> Unit
) {
    val autoposColors = LocalAutoposColors.current

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.WarningAmber,
            contentDescription = null,
            tint = ShopeeOrange,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.settings_auto_disable_title),
                style = MaterialTheme.typography.titleMedium,
                color = autoposColors.darkOrangeText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.settings_auto_disable_desc),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
            color = if (enabled) autoposColors.softOrangeChipBg else MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                text = stringResource(R.string.auto_disable_count_badge, threshold),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (enabled) autoposColors.softOrangeChipText else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Switch(
            checked = enabled,
            onCheckedChange = onToggleEnabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = ShopeeOrange,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                uncheckedBorderColor = MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier.testTag("settings_auto_disable_switch")
        )
        IconButton(
            onClick = onEditClick,
            modifier = Modifier.testTag("settings_auto_disable_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.settings_auto_disable_title),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun MinimalSettingRow(
    title: String,
    description: String,
    icon: ImageVector,
    badgeBg: Color,
    badgeTextColor: Color,
    statusLabel: String,
    testTag: String,
    onClick: () -> Unit
) {
    val autoposColors = LocalAutoposColors.current

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ShopeeOrange,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = autoposColors.darkOrangeText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = description,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
            color = badgeBg,
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = badgeTextColor,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        IconButton(
            onClick = onClick,
            modifier = Modifier.testTag(testTag)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
