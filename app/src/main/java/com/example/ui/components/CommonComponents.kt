package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwipeUp
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.StepEntity
import com.example.data.model.StepType
import com.example.service.ExecutionState
import com.example.ui.theme.ArchivoBlackDisplay
import com.example.ui.theme.PlusJakartaSansFont
import com.example.ui.theme.ShopeeOrange
import com.example.ui.theme.ShopeeOrangeBright
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AutoposAppHeader(
    modifier: Modifier = Modifier,
    trailingContent: @Composable (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.horizontalGradient(
                    colors = listOf(ShopeeOrange, ShopeeOrangeBright)
                )
            )
            .statusBarsPadding()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 2.dp, bottom = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.autopos_icon_fg_1796907908324),
                    contentDescription = stringResource(R.string.app_name),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontFamily = ArchivoBlackDisplay,
                            fontWeight = FontWeight.Black,
                            fontSize = 22.sp,
                            lineHeight = 24.sp,
                            letterSpacing = 0.6.sp
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.app_subtitle),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = PlusJakartaSansFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            lineHeight = 15.sp
                        ),
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (trailingContent != null) {
                CompositionLocalProvider(LocalContentColor provides Color.White) {
                    trailingContent()
                }
            }
        }
    }
}

@Composable
fun ActiveExecutionBanner(
    executionState: ExecutionState,
    onStopClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = executionState.isRunning,
        enter = expandVertically(),
        exit = shrinkVertically(),
        modifier = modifier
    ) {
        Surface(
            color = ShopeeOrange,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
            tonalElevation = 4.dp,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.banner_running, executionState.activeTitle),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(
                                R.string.banner_step_progress,
                                executionState.currentStepIndex + 1,
                                executionState.totalSteps,
                                executionState.currentStepSummary
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.92f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Button(
                        onClick = onStopClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.testTag("banner_stop_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Stop,
                            contentDescription = stringResource(R.string.action_stop),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_stop))
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                val progress = if (executionState.totalSteps > 0) {
                    (executionState.currentStepIndex + 1).toFloat() / executionState.totalSteps.toFloat()
                } else 0f
                LinearProgressIndicator(
                    progress = { progress },
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.3f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                )
            }
        }
    }
}

@Composable
fun StepTypeBadge(type: StepType, modifier: Modifier = Modifier) {
    val (label, icon, containerColor, contentColor) = when (type) {
        StepType.TAP -> Quadruple(
            stringResource(R.string.badge_tap),
            Icons.Filled.TouchApp,
            Color(0xFFFFEDE8),
            Color(0xFFC43414)
        )
        StepType.WAIT -> Quadruple(
            stringResource(R.string.badge_wait),
            Icons.Filled.HourglassTop,
            Color(0xFFFEF3C7),
            Color(0xFF92400E)
        )
        StepType.SWIPE -> Quadruple(
            stringResource(R.string.badge_swipe),
            Icons.Filled.SwipeUp,
            Color(0xFFFFE4D6),
            Color(0xFFC43414)
        )
        StepType.OPEN_APP -> Quadruple(
            stringResource(R.string.badge_open_app),
            Icons.Filled.Apps,
            Color(0xFFE0F2FE),
            Color(0xFF075985)
        )
        StepType.CLICK_BY_TEXT -> Quadruple(
            stringResource(R.string.badge_click_text),
            Icons.Filled.TextFields,
            Color(0xFFD1FAE5),
            Color(0xFF065F46)
        )
        StepType.CHECKER -> Quadruple(
            stringResource(R.string.badge_checker),
            Icons.Filled.FactCheck,
            Color(0xFFEDE9FE),
            Color(0xFF5B21B6)
        )
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = contentColor
            )
        }
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

fun stepDisplayTitle(context: Context, step: StepEntity): String {
    val cleanTitle = step.title.trim()
    if (cleanTitle.isNotEmpty()) return cleanTitle
    return when (step.type) {
        StepType.TAP -> context.getString(R.string.default_step_tap)
        StepType.WAIT -> context.getString(R.string.default_step_wait)
        StepType.SWIPE -> context.getString(R.string.default_step_swipe)
        StepType.OPEN_APP -> step.packageName.substringAfterLast('.').ifEmpty {
            context.getString(R.string.default_step_open_app)
        }
        StepType.CLICK_BY_TEXT -> step.textQuery.trim().ifEmpty {
            context.getString(R.string.default_step_click_text)
        }
        StepType.CHECKER -> step.textQuery.trim().ifEmpty {
            context.getString(R.string.default_step_checker)
        }
    }
}

fun compactStepLabel(step: StepEntity): String {
    val prefix = step.title.trim()
    val base = when (step.type) {
        StepType.TAP -> "TAP (${step.x1},${step.y1})"
        StepType.WAIT -> String.format(Locale.US, "WAIT %.1fs", step.durationMs / 1000.0)
        StepType.SWIPE -> "SWIPE (${step.x1},${step.y1}→${step.x2},${step.y2})"
        StepType.OPEN_APP -> "OPEN ${step.packageName.substringAfterLast('.').ifEmpty { "App" }}"
        StepType.CLICK_BY_TEXT -> "CLICK \"${step.textQuery.take(14)}\""
        StepType.CHECKER -> "CHECK \"${step.textQuery.take(14)}\""
    }
    return if (prefix.isNotEmpty() && step.type != StepType.WAIT) "$prefix ($base)" else base
}

@Composable
fun localizedDayShort(isoDay: Int): String = when (isoDay) {
    1 -> stringResource(R.string.day_mon)
    2 -> stringResource(R.string.day_tue)
    3 -> stringResource(R.string.day_wed)
    4 -> stringResource(R.string.day_thu)
    5 -> stringResource(R.string.day_fri)
    6 -> stringResource(R.string.day_sat)
    7 -> stringResource(R.string.day_sun)
    else -> "?"
}

@Composable
fun localizedDaysSummary(days: Set<Int>): String {
    val context = LocalContext.current
    return when {
        days.size == 7 -> stringResource(R.string.days_every_day)
        days == setOf(1, 2, 3, 4, 5) -> stringResource(R.string.days_mon_fri)
        days == setOf(6, 7) -> stringResource(R.string.days_sat_sun)
        days.isEmpty() -> stringResource(R.string.days_none)
        else -> days.sorted().joinToString(", ") { iso ->
            when (iso) {
                1 -> context.getString(R.string.day_mon)
                2 -> context.getString(R.string.day_tue)
                3 -> context.getString(R.string.day_wed)
                4 -> context.getString(R.string.day_thu)
                5 -> context.getString(R.string.day_fri)
                6 -> context.getString(R.string.day_sat)
                7 -> context.getString(R.string.day_sun)
                else -> "?"
            }
        }
    }
}

fun formatTimestamp(millis: Long): String {
    val formatter = SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault())
    return formatter.format(Date(millis))
}

fun formatNextScheduleTime(millis: Long): String {
    val formatter = SimpleDateFormat("EEE, HH:mm", Locale.getDefault())
    return formatter.format(Date(millis))
}

object SystemSettingsShortcuts {
    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openExactAlarmSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val started = runCatching { context.startActivity(intent) }.isSuccess
            if (!started) {
                val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(fallback) }
            }
        }
    }

    fun openBatteryOptimizationSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val requestIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val started = runCatching { context.startActivity(requestIntent) }.isSuccess
            if (!started) {
                val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(fallback) }
            }
        }
    }

    fun openOverlaySettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val started = runCatching { context.startActivity(intent) }.isSuccess
        if (!started) {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }
}
