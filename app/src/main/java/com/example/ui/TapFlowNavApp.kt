package com.example.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.ui.logs.LogsScreen
import com.example.ui.schedules.ScheduleEditorScreen
import com.example.ui.schedules.SchedulesScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.TelegramSettingsScreen
import com.example.ui.tapflows.TapFlowEditorScreen
import com.example.ui.tapflows.TapFlowsScreen
import com.example.ui.theme.ShopeeOrange
import kotlinx.coroutines.launch

object Routes {
    const val SCHEDULE = "schedule"
    const val TAP_FLOW = "tap_flow"
    const val LOGS = "logs"
    const val SETTINGS = "settings"
    const val TELEGRAM_SETTINGS = "telegram_settings"
    const val SCHEDULE_EDITOR = "schedule_editor/{scheduleId}"
    const val TAP_FLOW_EDITOR = "tap_flow_editor/{tapFlowId}"

    fun scheduleEditorRoute(scheduleId: Long): String = "schedule_editor/$scheduleId"
    fun tapFlowEditorRoute(tapFlowId: Long): String = "tap_flow_editor/$tapFlowId"
}

private data class TopDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun TapFlowNavApp(
    mainViewModel: MainViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val schedules by mainViewModel.schedules.collectAsStateWithLifecycle()
    val tapFlows by mainViewModel.tapFlows.collectAsStateWithLifecycle()
    val logs by mainViewModel.logs.collectAsStateWithLifecycle()
    val executionState by mainViewModel.executionState.collectAsStateWithLifecycle()
    val checkerTimeoutMs by mainViewModel.checkerTimeoutMs.collectAsStateWithLifecycle()
    val autoDisableEnabled by mainViewModel.autoDisableEnabled.collectAsStateWithLifecycle()
    val autoDisableThreshold by mainViewModel.autoDisableThreshold.collectAsStateWithLifecycle()
    val telegramSettings by mainViewModel.telegramSettings.collectAsStateWithLifecycle()
    val isTelegramTesting by mainViewModel.isTelegramTesting.collectAsStateWithLifecycle()
    val telegramTestFeedback by mainViewModel.telegramTestFeedback.collectAsStateWithLifecycle()
    val systemStatus by mainViewModel.systemStatus.collectAsStateWithLifecycle()
    val installedApps by mainViewModel.installedApps.collectAsStateWithLifecycle()
    val latestLogByScheduleId = remember(logs) {
        logs.mapNotNull { log -> log.scheduleId?.let { id -> id to log } }
            .distinctBy { it.first }
            .toMap()
    }

    var pendingExportTapFlowId by remember { mutableStateOf<Long?>(null) }

    val exportAllTapFlowsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            mainViewModel.exportAllTapFlows(context.contentResolver, uri)
        }
    }

    val exportSingleTapFlowLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val flowId = pendingExportTapFlowId
        pendingExportTapFlowId = null
        if (uri != null && flowId != null) {
            mainViewModel.exportSingleTapFlow(context.contentResolver, flowId, uri)
        }
    }

    val importTapFlowsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            mainViewModel.importTapFlows(context.contentResolver, uri)
        }
    }

    LaunchedEffect(Unit) {
        mainViewModel.uiMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                mainViewModel.refreshSystemStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val topDestinations = remember {
        listOf(
            TopDestination(
                route = Routes.SCHEDULE,
                labelRes = R.string.nav_schedule,
                selectedIcon = Icons.Filled.Schedule,
                unselectedIcon = Icons.Outlined.Schedule,
                testTag = "nav_tab_schedule"
            ),
            TopDestination(
                route = Routes.TAP_FLOW,
                labelRes = R.string.nav_tap_flow,
                selectedIcon = Icons.Filled.TouchApp,
                unselectedIcon = Icons.Outlined.TouchApp,
                testTag = "nav_tab_tap_flow"
            ),
            TopDestination(
                route = Routes.LOGS,
                labelRes = R.string.nav_logs,
                selectedIcon = Icons.Filled.History,
                unselectedIcon = Icons.Outlined.History,
                testTag = "nav_tab_logs"
            ),
            TopDestination(
                route = Routes.SETTINGS,
                labelRes = R.string.nav_settings,
                selectedIcon = Icons.Filled.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                testTag = "nav_tab_settings"
            )
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showTopLevelNav = currentRoute in topDestinations.map { it.route }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showTopLevelNav && !useRail) {
                    Column(modifier = Modifier.background(ShopeeOrange)) {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = Color.White.copy(alpha = 0.25f)
                        )
                        NavigationBar(
                            containerColor = ShopeeOrange,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            topDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                val label = stringResource(dest.labelRes)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(dest.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = ShopeeOrange,
                                        selectedTextColor = Color.White,
                                        indicatorColor = Color.White,
                                        unselectedIconColor = Color.White.copy(alpha = 0.80f),
                                        unselectedTextColor = Color.White.copy(alpha = 0.80f)
                                    ),
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopLevelNav && useRail) {
                    NavigationRail(
                        containerColor = ShopeeOrange,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)
                    ) {
                        topDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            val label = stringResource(dest.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ShopeeOrange,
                                    selectedTextColor = Color.White,
                                    indicatorColor = Color.White,
                                    unselectedIconColor = Color.White.copy(alpha = 0.80f),
                                    unselectedTextColor = Color.White.copy(alpha = 0.80f)
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = Routes.SCHEDULE,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(Routes.SCHEDULE) {
                        SchedulesScreen(
                            schedules = schedules,
                            latestLogByScheduleId = latestLogByScheduleId,
                            executionState = executionState,
                            systemStatus = systemStatus,
                            onCreateSchedule = {
                                navController.navigate(Routes.scheduleEditorRoute(0L))
                            },
                            onEditSchedule = { id ->
                                navController.navigate(Routes.scheduleEditorRoute(id))
                            },
                            onStopExecution = mainViewModel::stopExecution,
                            onToggleScheduleEnabled = mainViewModel::toggleScheduleEnabled,
                            onDuplicateSchedule = mainViewModel::duplicateSchedule,
                            onDeleteSchedule = mainViewModel::deleteSchedule
                        )
                    }

                    composable(
                        route = Routes.SCHEDULE_EDITOR,
                        arguments = listOf(navArgument("scheduleId") { type = NavType.LongType })
                    ) { backStackEntry ->
                        val scheduleId = backStackEntry.arguments?.getLong("scheduleId") ?: 0L
                        ScheduleEditorScreen(
                            scheduleId = scheduleId,
                            availableTapFlows = tapFlows,
                            executionState = executionState,
                            onRunScheduleById = mainViewModel::runScheduleById,
                            onStopExecution = mainViewModel::stopExecution,
                            onGoToCreateTapFlow = {
                                navController.navigate(Routes.tapFlowEditorRoute(0L))
                            },
                            onBack = { navController.popBackStack() },
                            onShowMessage = { msg ->
                                scope.launch {
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }

                    composable(Routes.TAP_FLOW) {
                        TapFlowsScreen(
                            tapFlows = tapFlows,
                            executionState = executionState,
                            onCreateTapFlow = {
                                navController.navigate(Routes.tapFlowEditorRoute(0L))
                            },
                            onEditTapFlow = { id ->
                                navController.navigate(Routes.tapFlowEditorRoute(id))
                            },
                            onRunTapFlow = mainViewModel::runTapFlow,
                            onStopExecution = mainViewModel::stopExecution,
                            onDuplicateTapFlow = mainViewModel::duplicateTapFlow,
                            onDeleteTapFlow = mainViewModel::deleteTapFlow,
                            onImportJson = {
                                importTapFlowsLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
                            },
                            onExportAllJson = {
                                exportAllTapFlowsLauncher.launch("autopos_tap_flows.json")
                            },
                            onExportSingleJson = { flow ->
                                pendingExportTapFlowId = flow.tapFlow.id
                                val safeName = flow.tapFlow.name
                                    .lowercase()
                                    .replace(Regex("[^a-z0-9]+"), "_")
                                    .trim('_')
                                    .ifEmpty { "flow" }
                                exportSingleTapFlowLauncher.launch("autopos_flow_$safeName.json")
                            }
                        )
                    }

                    composable(
                        route = Routes.TAP_FLOW_EDITOR,
                        arguments = listOf(navArgument("tapFlowId") { type = NavType.LongType })
                    ) { backStackEntry ->
                        val tapFlowId = backStackEntry.arguments?.getLong("tapFlowId") ?: 0L
                        TapFlowEditorScreen(
                            tapFlowId = tapFlowId,
                            executionState = executionState,
                            installedApps = installedApps,
                            onLoadInstalledApps = {
                                mainViewModel.loadInstalledApps(context.packageManager)
                            },
                            onRunSavedTapFlow = mainViewModel::runTapFlowById,
                            onStopExecution = mainViewModel::stopExecution,
                            onBack = { navController.popBackStack() },
                            onShowMessage = { msg ->
                                scope.launch {
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }

                    composable(Routes.LOGS) {
                        LogsScreen(
                            logs = logs,
                            executionState = executionState,
                            onStopExecution = mainViewModel::stopExecution,
                            onClearLogs = mainViewModel::clearLogs
                        )
                    }

                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            systemStatus = systemStatus,
                            checkerTimeoutMs = checkerTimeoutMs,
                            autoDisableEnabled = autoDisableEnabled,
                            autoDisableThreshold = autoDisableThreshold,
                            telegramEnabled = telegramSettings.enabled,
                            executionState = executionState,
                            onUpdateCheckerTimeoutMs = mainViewModel::updateCheckerTimeoutMs,
                            onUpdateAutoDisableEnabled = mainViewModel::updateAutoDisableEnabled,
                            onUpdateAutoDisableThreshold = mainViewModel::updateAutoDisableThreshold,
                            onOpenTelegramSettings = {
                                navController.navigate(Routes.TELEGRAM_SETTINGS)
                            },
                            onStopExecution = mainViewModel::stopExecution
                        )
                    }

                    composable(Routes.TELEGRAM_SETTINGS) {
                        TelegramSettingsScreen(
                            initialSettings = telegramSettings,
                            isTesting = isTelegramTesting,
                            lastTestFeedback = telegramTestFeedback,
                            onSave = mainViewModel::saveTelegramSettings,
                            onTestSend = mainViewModel::testTelegramSend,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
