package com.example.ui.schedules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.TimeOfDay
import com.example.data.model.TimeRange
import com.example.ui.theme.ShopeeOrange

@Composable
fun ManualTimeRangeDialog(
    onConfirm: (TimeRange) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var startText by remember { mutableStateOf("09:00") }
    var endText by remember { mutableStateOf("09:15") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun validateAndSubmit() {
        val start = TimeOfDay.parseOrNull(startText)
        if (start == null) {
            errorMessage = context.getString(R.string.error_invalid_start_time)
            return
        }
        val end = TimeOfDay.parseOrNull(endText)
        if (end == null) {
            errorMessage = context.getString(R.string.error_invalid_end_time)
            return
        }
        if (end < start) {
            errorMessage = context.getString(R.string.error_end_before_start)
            return
        }
        onConfirm(TimeRange(start = start, end = end))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_time_range_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.add_time_range_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = startText,
                        onValueChange = {
                            startText = it.filter { ch -> ch.isDigit() || ch == ':' }.take(5)
                            errorMessage = null
                        },
                        label = { Text(stringResource(R.string.start_time_label)) },
                        placeholder = { Text("08:00") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manual_start_time_input")
                    )
                    OutlinedTextField(
                        value = endText,
                        onValueChange = {
                            endText = it.filter { ch -> ch.isDigit() || ch == ':' }.take(5)
                            errorMessage = null
                        },
                        label = { Text(stringResource(R.string.end_time_label)) },
                        placeholder = { Text("08:30") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manual_end_time_input")
                    )
                }
                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { validateAndSubmit() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ShopeeOrange,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("manual_time_confirm_button")
            ) {
                Text(stringResource(R.string.action_add))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
