package com.example.ui.logs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ExecutionLogEntity
import com.example.data.model.ExecutionResult
import com.example.service.ExecutionState
import com.example.ui.components.ActiveExecutionBanner
import com.example.ui.components.AutoposAppHeader
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.LocalAutoposColors
import com.example.ui.theme.ShopeeOrange

@Composable
fun LogsScreen(
    logs: List<ExecutionLogEntity>,
    executionState: ExecutionState,
    onStopExecution: () -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val autoposColors = LocalAutoposColors.current
    var confirmClear by remember { mutableStateOf(false) }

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
                AutoposAppHeader(
                    trailingContent = {
                        if (logs.isNotEmpty()) {
                            IconButton(
                                onClick = { confirmClear = true },
                                modifier = Modifier.testTag("clear_logs_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteSweep,
                                    contentDescription = stringResource(R.string.action_clear_logs)
                                )
                            }
                        }
                    }
                )

                ActiveExecutionBanner(
                    executionState = executionState,
                    onStopClick = onStopExecution
                )

                if (logs.isEmpty()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = null,
                            tint = ShopeeOrange,
                            modifier = Modifier.size(52.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.empty_logs_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = autoposColors.darkOrangeText,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.empty_logs_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(logs, key = { _, log -> log.id }) { index, log ->
                            MinimalLogRow(log = log)
                            if (index < logs.lastIndex) {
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

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.clear_logs_title)) },
            text = { Text(stringResource(R.string.clear_logs_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearLogs()
                        confirmClear = false
                    }
                ) {
                    Text(
                        stringResource(R.string.action_clear),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun MinimalLogRow(log: ExecutionLogEntity) {
    val autoposColors = LocalAutoposColors.current
    val (statusLabel, icon, statusColor) = when (log.result) {
        ExecutionResult.SUCCESS -> Triple(
            stringResource(R.string.result_success),
            Icons.Filled.CheckCircle,
            autoposColors.successText
        )
        ExecutionResult.STOPPED -> Triple(
            stringResource(R.string.result_stopped),
            Icons.Filled.StopCircle,
            autoposColors.warningText
        )
        ExecutionResult.FAILED -> Triple(
            stringResource(R.string.result_failed),
            Icons.Filled.Error,
            autoposColors.errorText
        )
    }

    val durationMs = (log.finishedAtMillis - log.startedAtMillis).coerceAtLeast(0L)
    val durationStr = if (durationMs < 1000L) "${durationMs}ms" else "%.1fs".format(durationMs / 1000f)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("log_card_${log.id}")
    ) {
        Icon(
            imageVector = icon,
            contentDescription = statusLabel,
            tint = statusColor,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = autoposColors.darkOrangeText)) {
                    append(log.profileName)
                }
                append(" — ")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = statusColor)) {
                    append(statusLabel)
                }
                append(" ($durationStr)\n")
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                    append("${formatTimestamp(log.startedAtMillis)} • ${log.triggerSource} • ${log.message}")
                }
            },
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
    }
}
