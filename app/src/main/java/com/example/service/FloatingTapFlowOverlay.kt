package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.StepEntity
import com.example.data.local.TapFlowEntity
import com.example.data.local.TapFlowWithSteps
import com.example.data.model.StepType
import com.example.ui.InstalledAppInfo
import com.example.ui.components.compactStepLabel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

object FloatingTapFlowOverlay {

    private val mainHandler = Handler(Looper.getMainLooper())

    private var windowManager: WindowManager? = null
    private var activeView: View? = null
    private var captureOverlayView: View? = null
    private var scope: CoroutineScope? = null

    private var activeTapFlowId: Long = 0L
    private var latestFlow: TapFlowWithSteps? = null
    private var isMinimized: Boolean = false
    private var isStepsExpanded: Boolean = true
    private var activeInlineEditor: InlineEditor = InlineEditor.NONE
    private var hiddenForExecution: Boolean = false
    private var customWaitDurationMs: Long = 1000L
    private var cachedApps: List<InstalledAppInfo> = emptyList()

    private var panelParams: WindowManager.LayoutParams? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private enum class InlineEditor {
        NONE,
        WAIT,
        TEXT,
        CHECKER,
        APP
    }

    private enum class CaptureMode {
        TAP,
        SWIPE
    }

    fun canLaunch(context: Context): Boolean {
        return Settings.canDrawOverlays(context) || TapAccessibilityService.instance != null
    }

    fun launch(context: Context, tapFlowId: Long = 0L): Boolean {
        val canDraw = Settings.canDrawOverlays(context)
        val accessibilityService = TapAccessibilityService.instance
        if (!canDraw && accessibilityService == null) {
            return false
        }

        val appContext = context.applicationContext
        val useAppOverlay = canDraw
        val hostContext = if (useAppOverlay) appContext else accessibilityService!!
        val wm = hostContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return false
        val overlayType = if (useAppOverlay) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
        } else {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        }

        mainHandler.post {
            CoordinatePickerOverlay.dismiss()
            dismissImmediate()

            windowManager = wm
            isMinimized = false
            isStepsExpanded = true
            activeInlineEditor = InlineEditor.NONE
            hiddenForExecution = false

            val activeScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
            scope = activeScope

            activeScope.launch {
                val dao = AppDatabase.getInstance(appContext).tapFlowDao()
                val resolvedId = withContext(Dispatchers.IO) {
                    if (tapFlowId != 0L && dao.getTapFlowWithSteps(tapFlowId) != null) {
                        tapFlowId
                    } else {
                        val now = System.currentTimeMillis()
                        val existingCount = dao.getAllTapFlowsOnce().size
                        dao.insertTapFlow(
                            TapFlowEntity(
                                name = "Floating Flow #${existingCount + 1}",
                                createdAt = now,
                                updatedAt = now
                            )
                        )
                    }
                }
                activeTapFlowId = resolvedId
                latestFlow = withContext(Dispatchers.IO) {
                    dao.getTapFlowWithSteps(resolvedId)
                }

                renderFloatingInterface(appContext, hostContext, wm, overlayType)

                launch {
                    dao.observeAllTapFlows().collect { flows ->
                        val updated = flows.firstOrNull { it.tapFlow.id == activeTapFlowId }
                        if (updated != null) {
                            latestFlow = updated
                            if (captureOverlayView == null && !hiddenForExecution && activeInlineEditor == InlineEditor.NONE) {
                                renderFloatingInterface(appContext, hostContext, wm, overlayType)
                            }
                        }
                    }
                }

                launch {
                    ExecutionManager.getInstance(appContext).executionState.collect { exec ->
                        if (hiddenForExecution && !exec.isRunning) {
                            hiddenForExecution = false
                            renderFloatingInterface(appContext, hostContext, wm, overlayType)
                        }
                    }
                }
            }
        }
        return true
    }

    fun dismiss() {
        mainHandler.post { dismissImmediate() }
    }

    private fun dismissImmediate() {
        removeCaptureViewImmediate()
        removeMainViewImmediate()
        scope?.cancel()
        scope = null
        windowManager = null
        latestFlow = null
        activeTapFlowId = 0L
        panelParams = null
        bubbleParams = null
        activeInlineEditor = InlineEditor.NONE
        hiddenForExecution = false
    }

    private fun removeMainViewImmediate() {
        val view = activeView ?: return
        runCatching { windowManager?.removeViewImmediate(view) }
        activeView = null
    }

    private fun removeCaptureViewImmediate() {
        val view = captureOverlayView ?: return
        runCatching { windowManager?.removeViewImmediate(view) }
        captureOverlayView = null
    }

    private fun renderFloatingInterface(
        appContext: Context,
        hostContext: Context,
        wm: WindowManager,
        overlayType: Int
    ) {
        if (hiddenForExecution || captureOverlayView != null) return
        removeMainViewImmediate()
        if (isMinimized) {
            showMinimizedBubble(appContext, hostContext, wm, overlayType)
        } else {
            showExpandedPanel(appContext, hostContext, wm, overlayType)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showMinimizedBubble(
        appContext: Context,
        hostContext: Context,
        wm: WindowManager,
        overlayType: Int
    ) {
        val density = hostContext.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val stepCount = latestFlow?.orderedSteps?.size ?: 0
        val bubble = LinearLayout(hostContext).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#EE4D2D"), Color.parseColor("#FF6633"))
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(2), Color.WHITE)
            }
            elevation = dp(10).toFloat()
        }

        val badgeLabel = TextView(hostContext).apply {
            text = appContext.getString(R.string.overlay_flow_badge, stepCount)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
        }
        bubble.addView(badgeLabel, LinearLayout.LayoutParams(dp(42), dp(42)))

        val params = bubbleParams ?: WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(160)
        }
        bubbleParams = params

        attachDragOrClickTouch(
            targetView = bubble,
            wm = wm,
            params = params,
            onClick = {
                isMinimized = false
                renderFloatingInterface(appContext, hostContext, wm, overlayType)
            }
        )

        runCatching {
            wm.addView(bubble, params)
            activeView = bubble
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showExpandedPanel(
        appContext: Context,
        hostContext: Context,
        wm: WindowManager,
        overlayType: Int
    ) {
        val density = hostContext.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val isDarkTheme = (appContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val panelBgHex = if (isDarkTheme) "#F52B2B30" else "#F5F3F4F6"
        val innerCardBgHex = if (isDarkTheme) "#36363D" else "#E5E7EB"
        val inputBgHex = if (isDarkTheme) "#1E1E24" else "#FFFFFF"
        val primaryTextHex = if (isDarkTheme) "#FFFFFF" else "#111827"
        val secondaryTextHex = if (isDarkTheme) "#A1A1AA" else "#6B7280"
        val emptyHintHex = if (isDarkTheme) "#D4D4D8" else "#4B5563"
        val orangeLabelHex = if (isDarkTheme) "#FFB5A0" else "#C43414"
        val checkerLabelHex = if (isDarkTheme) "#DDD6FE" else "#6D28D9"
        val neutralBtnBgHex = if (isDarkTheme) "#4B5563" else "#D1D5DB"
        val neutralBtnFgHex = if (isDarkTheme) "#FFFFFF" else "#111827"
        val disabledBtnFgHex = if (isDarkTheme) "#A1A1AA" else "#6B7280"
        val closeBgHex = if (isDarkTheme) "#3B1510" else "#FEE2E2"
        val dangerHex = if (isDarkTheme) "#FCA5A5" else "#DC2626"

        val flow = latestFlow
        val flowName = flow?.tapFlow?.name ?: "Tap Flow"
        val steps = flow?.orderedSteps.orEmpty()

        val root = LinearLayout(hostContext).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor(panelBgHex))
                cornerRadius = dp(18).toFloat()
                setStroke(dp(2), Color.parseColor("#EE4D2D"))
            }
            elevation = dp(12).toFloat()
        }

        // 1. Draggable Header Row
        val headerRow = LinearLayout(hostContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }

        val dotBadge = View(hostContext).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#EE4D2D"))
            }
        }
        headerRow.addView(dotBadge, LinearLayout.LayoutParams(dp(10), dp(10)).apply {
            rightMargin = dp(8)
        })

        val titleColumn = LinearLayout(hostContext).apply {
            orientation = LinearLayout.VERTICAL
        }
        val titleText = TextView(hostContext).apply {
            text = flowName
            setTextColor(Color.parseColor(primaryTextHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val subtitleText = TextView(hostContext).apply {
            text = appContext.getString(R.string.overlay_drag_hint, steps.size)
            setTextColor(Color.parseColor(orangeLabelHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            maxLines = 1
        }
        titleColumn.addView(titleText)
        titleColumn.addView(subtitleText)
        headerRow.addView(
            titleColumn,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )

        val minimizeBtn = createHeaderChip(hostContext, "–", "#EE4D2D", "#FFFFFF") {
            activeInlineEditor = InlineEditor.NONE
            isMinimized = true
            renderFloatingInterface(appContext, hostContext, wm, overlayType)
        }
        val closeBtn = createHeaderChip(hostContext, "×", closeBgHex, dangerHex) {
            dismiss()
        }
        headerRow.addView(minimizeBtn, LinearLayout.LayoutParams(dp(34), dp(30)).apply {
            leftMargin = dp(6)
        })
        headerRow.addView(closeBtn, LinearLayout.LayoutParams(dp(34), dp(30)).apply {
            leftMargin = dp(6)
        })

        root.addView(headerRow)

        // 2. Primary Floating Actions Row 1: + Tap, + Swipe, + Wait
        val actionsRow1 = LinearLayout(hostContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val addTapBtn = createActionPill(
            context = hostContext,
            label = appContext.getString(R.string.step_type_tap),
            bgHex = "#EE4D2D",
            fgHex = "#FFFFFF"
        ) {
            activeInlineEditor = InlineEditor.NONE
            removeMainViewImmediate()
            showEdgeToEdgeCaptureOverlay(
                appContext = appContext,
                hostContext = hostContext,
                wm = wm,
                overlayType = overlayType,
                mode = CaptureMode.TAP,
                onComplete = {
                    renderFloatingInterface(appContext, hostContext, wm, overlayType)
                }
            )
        }

        val addSwipeBtn = createActionPill(
            context = hostContext,
            label = appContext.getString(R.string.step_type_swipe),
            bgHex = "#EE4D2D",
            fgHex = "#FFFFFF"
        ) {
            activeInlineEditor = InlineEditor.NONE
            removeMainViewImmediate()
            showEdgeToEdgeCaptureOverlay(
                appContext = appContext,
                hostContext = hostContext,
                wm = wm,
                overlayType = overlayType,
                mode = CaptureMode.SWIPE,
                onComplete = {
                    renderFloatingInterface(appContext, hostContext, wm, overlayType)
                }
            )
        }

        val addWaitBtn = createActionPill(
            context = hostContext,
            label = appContext.getString(R.string.step_type_wait),
            bgHex = if (activeInlineEditor == InlineEditor.WAIT) "#FF6633" else "#EE4D2D",
            fgHex = "#FFFFFF"
        ) {
            activeInlineEditor = if (activeInlineEditor == InlineEditor.WAIT) InlineEditor.NONE else InlineEditor.WAIT
            renderFloatingInterface(appContext, hostContext, wm, overlayType)
        }

        actionsRow1.addView(addTapBtn, LinearLayout.LayoutParams(0, dp(36), 1f).apply {
            rightMargin = dp(5)
        })
        actionsRow1.addView(addSwipeBtn, LinearLayout.LayoutParams(0, dp(36), 1f).apply {
            rightMargin = dp(5)
        })
        actionsRow1.addView(addWaitBtn, LinearLayout.LayoutParams(0, dp(36), 1f))
        root.addView(actionsRow1)

        // 2b. Floating Actions Row 2: + Text, + App, + Checker
        val actionsRow2 = LinearLayout(hostContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val addTextBtn = createActionPill(
            context = hostContext,
            label = appContext.getString(R.string.step_type_text),
            bgHex = if (activeInlineEditor == InlineEditor.TEXT) "#FF6633" else "#EE4D2D",
            fgHex = "#FFFFFF"
        ) {
            activeInlineEditor = if (activeInlineEditor == InlineEditor.TEXT) InlineEditor.NONE else InlineEditor.TEXT
            renderFloatingInterface(appContext, hostContext, wm, overlayType)
        }

        val addAppBtn = createActionPill(
            context = hostContext,
            label = appContext.getString(R.string.step_type_app),
            bgHex = if (activeInlineEditor == InlineEditor.APP) "#FF6633" else "#EE4D2D",
            fgHex = "#FFFFFF"
        ) {
            if (activeInlineEditor == InlineEditor.APP) {
                activeInlineEditor = InlineEditor.NONE
                renderFloatingInterface(appContext, hostContext, wm, overlayType)
            } else {
                activeInlineEditor = InlineEditor.APP
                if (cachedApps.isEmpty()) {
                    scope?.launch(Dispatchers.IO) {
                        val pm = appContext.packageManager
                        val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
                        val apps = pm.queryIntentActivities(intent, 0)
                            .mapNotNull { ri ->
                                val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
                                val lbl = ri.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
                                InstalledAppInfo(lbl, pkg)
                            }
                            .distinctBy { it.packageName }
                            .sortedBy { it.label.lowercase() }
                        withContext(Dispatchers.Main) {
                            cachedApps = apps
                            if (activeInlineEditor == InlineEditor.APP) {
                                renderFloatingInterface(appContext, hostContext, wm, overlayType)
                            }
                        }
                    }
                }
                renderFloatingInterface(appContext, hostContext, wm, overlayType)
            }
        }

        val addCheckerBtn = createActionPill(
            context = hostContext,
            label = appContext.getString(R.string.step_type_checker),
            bgHex = if (activeInlineEditor == InlineEditor.CHECKER) "#7C3AED" else "#6D28D9",
            fgHex = "#FFFFFF"
        ) {
            activeInlineEditor = if (activeInlineEditor == InlineEditor.CHECKER) InlineEditor.NONE else InlineEditor.CHECKER
            renderFloatingInterface(appContext, hostContext, wm, overlayType)
        }

        actionsRow2.addView(addTextBtn, LinearLayout.LayoutParams(0, dp(36), 1f).apply {
            rightMargin = dp(5)
        })
        actionsRow2.addView(addAppBtn, LinearLayout.LayoutParams(0, dp(36), 1f).apply {
            rightMargin = dp(5)
        })
        actionsRow2.addView(addCheckerBtn, LinearLayout.LayoutParams(0, dp(36), 1f))
        root.addView(
            actionsRow2,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(6)
            }
        )

        // 2c. Inline Editors
        var focusableInput1: EditText? = null
        var focusableInput2: EditText? = null

        when (activeInlineEditor) {
            InlineEditor.WAIT -> {
                val waitPanel = LinearLayout(hostContext).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(10), dp(10), dp(10), dp(10))
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor(innerCardBgHex))
                        cornerRadius = dp(12).toFloat()
                        setStroke(dp(1), Color.parseColor("#EE4D2D"))
                    }
                }

                val waitHeader = TextView(hostContext).apply {
                    text = appContext.getString(R.string.overlay_custom_wait_header)
                    setTextColor(Color.parseColor(orangeLabelHex))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    typeface = Typeface.DEFAULT_BOLD
                }
                waitPanel.addView(waitHeader)

                val secRow = LinearLayout(hostContext).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }

                val secField = EditText(hostContext).apply {
                    inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                    setText(String.format(Locale.US, "%.1f", customWaitDurationMs / 1000.0))
                    setTextColor(Color.parseColor(primaryTextHex))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setSingleLine(true)
                    setPadding(dp(10), dp(6), dp(10), dp(6))
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor(inputBgHex))
                        cornerRadius = dp(8).toFloat()
                    }
                }
                focusableInput1 = secField

                val unitLabel = TextView(hostContext).apply {
                    text = appContext.getString(R.string.unit_second)
                    setTextColor(Color.parseColor(primaryTextHex))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(dp(8), 0, dp(4), 0)
                }

                secRow.addView(secField, LinearLayout.LayoutParams(0, dp(36), 1f))
                secRow.addView(unitLabel)

                waitPanel.addView(
                    secRow,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(6) }
                )

                val confirmRow = LinearLayout(hostContext).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val addBtn = createActionPill(hostContext, appContext.getString(R.string.overlay_add_wait), "#EE4D2D", "#FFFFFF") {
                    val parsedSec = secField.text.toString().replace(',', '.').toDoubleOrNull()
                        ?: (customWaitDurationMs / 1000.0)
                    val parsedMs = (parsedSec * 1000.0).toLong().coerceIn(50L, 300_000L)
                    customWaitDurationMs = parsedMs
                    activeInlineEditor = InlineEditor.NONE
                    appendStep(
                        appContext = appContext,
                        step = StepEntity(
                            tapFlowId = activeTapFlowId,
                            title = "",
                            type = StepType.WAIT,
                            durationMs = parsedMs
                        )
                    ) {
                        mainHandler.post {
                            renderFloatingInterface(appContext, hostContext, wm, overlayType)
                        }
                    }
                }
                val cancelBtn = createActionPill(
                    hostContext,
                    appContext.getString(R.string.action_cancel),
                    neutralBtnBgHex,
                    neutralBtnFgHex
                ) {
                    activeInlineEditor = InlineEditor.NONE
                    renderFloatingInterface(appContext, hostContext, wm, overlayType)
                }
                confirmRow.addView(addBtn, LinearLayout.LayoutParams(0, dp(36), 1f).apply { rightMargin = dp(6) })
                confirmRow.addView(cancelBtn, LinearLayout.LayoutParams(0, dp(36), 0.7f))

                waitPanel.addView(
                    confirmRow,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(8) }
                )

                root.addView(
                    waitPanel,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(8) }
                )
            }

            InlineEditor.TEXT,
            InlineEditor.CHECKER -> {
                val isChecker = activeInlineEditor == InlineEditor.CHECKER
                val accentHex = if (isChecker) "#7C3AED" else "#EE4D2D"
                val textPanel = LinearLayout(hostContext).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(10), dp(10), dp(10), dp(10))
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor(innerCardBgHex))
                        cornerRadius = dp(12).toFloat()
                        setStroke(dp(1), Color.parseColor(accentHex))
                    }
                }
                val header = TextView(hostContext).apply {
                    text = appContext.getString(
                        if (isChecker) R.string.overlay_custom_checker_header else R.string.overlay_custom_text_header
                    )
                    setTextColor(Color.parseColor(if (isChecker) checkerLabelHex else orangeLabelHex))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    typeface = Typeface.DEFAULT_BOLD
                }
                textPanel.addView(header)

                val titleField = EditText(hostContext).apply {
                    hint = appContext.getString(R.string.step_title_placeholder)
                    setHintTextColor(Color.parseColor(secondaryTextHex))
                    setTextColor(Color.parseColor(primaryTextHex))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setSingleLine(true)
                    setPadding(dp(10), dp(6), dp(10), dp(6))
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor(inputBgHex))
                        cornerRadius = dp(8).toFloat()
                    }
                }
                focusableInput1 = titleField
                textPanel.addView(
                    titleField,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(6) }
                )

                val queryField = EditText(hostContext).apply {
                    hint = appContext.getString(
                        if (isChecker) R.string.overlay_checker_query_hint else R.string.overlay_text_query_hint
                    )
                    setHintTextColor(Color.parseColor(secondaryTextHex))
                    setTextColor(Color.parseColor(primaryTextHex))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setSingleLine(true)
                    setPadding(dp(10), dp(6), dp(10), dp(6))
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor(inputBgHex))
                        cornerRadius = dp(8).toFloat()
                    }
                }
                focusableInput2 = queryField
                textPanel.addView(
                    queryField,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(6) }
                )

                val exactCheck = CheckBox(hostContext).apply {
                    text = appContext.getString(R.string.overlay_exact_match)
                    setTextColor(Color.parseColor(primaryTextHex))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    isChecked = false
                }
                textPanel.addView(exactCheck)

                val confirmRow = LinearLayout(hostContext).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val addBtn = createActionPill(
                    hostContext,
                    appContext.getString(if (isChecker) R.string.overlay_add_checker else R.string.overlay_add_text),
                    accentHex,
                    "#FFFFFF"
                ) {
                    val q = queryField.text.toString().trim()
                    if (q.isEmpty()) return@createActionPill
                    val t = titleField.text.toString().trim()
                    val stepType = if (isChecker) StepType.CHECKER else StepType.CLICK_BY_TEXT
                    activeInlineEditor = InlineEditor.NONE
                    appendStep(
                        appContext = appContext,
                        step = StepEntity(
                            tapFlowId = activeTapFlowId,
                            title = t,
                            type = stepType,
                            textQuery = q,
                            exactMatch = exactCheck.isChecked
                        )
                    ) {
                        mainHandler.post {
                            renderFloatingInterface(appContext, hostContext, wm, overlayType)
                        }
                    }
                }
                val cancelBtn = createActionPill(
                    hostContext,
                    appContext.getString(R.string.action_cancel),
                    neutralBtnBgHex,
                    neutralBtnFgHex
                ) {
                    activeInlineEditor = InlineEditor.NONE
                    renderFloatingInterface(appContext, hostContext, wm, overlayType)
                }
                confirmRow.addView(addBtn, LinearLayout.LayoutParams(0, dp(36), 1f).apply { rightMargin = dp(6) })
                confirmRow.addView(cancelBtn, LinearLayout.LayoutParams(0, dp(36), 0.7f))

                textPanel.addView(
                    confirmRow,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(4) }
                )

                root.addView(
                    textPanel,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(8) }
                )
            }

            InlineEditor.APP -> {
                val appPanel = LinearLayout(hostContext).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(10), dp(10), dp(10), dp(10))
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor(innerCardBgHex))
                        cornerRadius = dp(12).toFloat()
                        setStroke(dp(1), Color.parseColor("#EE4D2D"))
                    }
                }
                val headerRowApp = LinearLayout(hostContext).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val header = TextView(hostContext).apply {
                    text = appContext.getString(R.string.overlay_choose_app_header)
                    setTextColor(Color.parseColor(orangeLabelHex))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    typeface = Typeface.DEFAULT_BOLD
                }
                val closeAppPicker = TextView(hostContext).apply {
                    text = appContext.getString(R.string.action_cancel)
                    setTextColor(Color.parseColor(primaryTextHex))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(dp(8), dp(2), dp(4), dp(2))
                    setOnClickListener {
                        activeInlineEditor = InlineEditor.NONE
                        renderFloatingInterface(appContext, hostContext, wm, overlayType)
                    }
                }
                headerRowApp.addView(header, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                headerRowApp.addView(closeAppPicker)
                appPanel.addView(headerRowApp)

                val appScroll = ScrollView(hostContext)
                val appListCol = LinearLayout(hostContext).apply {
                    orientation = LinearLayout.VERTICAL
                }
                cachedApps.forEach { appInfo ->
                    val itemView = TextView(hostContext).apply {
                        text = "${appInfo.label} (${appInfo.packageName})"
                        setTextColor(Color.parseColor(primaryTextHex))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setPadding(dp(8), dp(8), dp(8), dp(8))
                        background = GradientDrawable().apply {
                            setColor(Color.parseColor(inputBgHex))
                            cornerRadius = dp(8).toFloat()
                        }
                        setOnClickListener {
                            activeInlineEditor = InlineEditor.NONE
                            appendStep(
                                appContext = appContext,
                                step = StepEntity(
                                    tapFlowId = activeTapFlowId,
                                    title = appInfo.label,
                                    type = StepType.OPEN_APP,
                                    packageName = appInfo.packageName
                                )
                            ) {
                                mainHandler.post {
                                    renderFloatingInterface(appContext, hostContext, wm, overlayType)
                                }
                            }
                        }
                    }
                    appListCol.addView(
                        itemView,
                        LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dp(4) }
                    )
                }
                appScroll.addView(appListCol)
                appPanel.addView(
                    appScroll,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(140)
                    ).apply { topMargin = dp(6) }
                )

                root.addView(
                    appPanel,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(8) }
                )
            }

            InlineEditor.NONE -> Unit
        }

        // 3. Full-width Test Button & Step Drawer Toggle
        val runBtn = createActionPill(
            context = hostContext,
            label = appContext.getString(R.string.action_test),
            bgHex = if (steps.isNotEmpty()) "#10B981" else neutralBtnBgHex,
            fgHex = if (steps.isNotEmpty()) "#FFFFFF" else disabledBtnFgHex
        ) {
            if (steps.isEmpty()) return@createActionPill
            if (TapAccessibilityService.instance == null) {
                subtitleText.text = appContext.getString(R.string.overlay_enable_service_warn)
                subtitleText.setTextColor(Color.parseColor(dangerHex))
                return@createActionPill
            }
            activeInlineEditor = InlineEditor.NONE
            hiddenForExecution = true
            removeMainViewImmediate()
            ExecutionManager.getInstance(appContext).runTapFlowById(
                tapFlowId = activeTapFlowId,
                triggerSource = appContext.getString(R.string.trigger_floating)
            )
        }
        root.addView(
            runBtn,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(38)
            ).apply {
                topMargin = dp(8)
            }
        )

        val footerRow = LinearLayout(hostContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, 0)
        }

        val toggleStepsText = TextView(hostContext).apply {
            text = if (isStepsExpanded) {
                appContext.getString(R.string.overlay_steps_expanded, steps.size)
            } else {
                appContext.getString(R.string.overlay_steps_collapsed, steps.size)
            }
            setTextColor(Color.parseColor(orangeLabelHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(4), dp(4), dp(8), dp(4))
            setOnClickListener {
                isStepsExpanded = !isStepsExpanded
                renderFloatingInterface(appContext, hostContext, wm, overlayType)
            }
        }
        footerRow.addView(
            toggleStepsText,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        root.addView(footerRow)

        // 4. Expandable Step List
        if (isStepsExpanded) {
            if (steps.isEmpty()) {
                val emptyHint = TextView(hostContext).apply {
                    text = appContext.getString(R.string.overlay_empty_hint)
                    setTextColor(Color.parseColor(emptyHintHex))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    setPadding(dp(4), dp(4), dp(4), dp(2))
                }
                root.addView(emptyHint)
            } else {
                val scroll = ScrollView(hostContext).apply {
                    isVerticalScrollBarEnabled = true
                }
                val listCol = LinearLayout(hostContext).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, dp(6), 0, 0)
                }

                steps.forEachIndexed { idx, step ->
                    val stepRow = LinearLayout(hostContext).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(10), dp(6), dp(6), dp(6))
                        background = GradientDrawable().apply {
                            setColor(Color.parseColor(innerCardBgHex))
                            cornerRadius = dp(10).toFloat()
                        }
                    }

                    val stepLabel = TextView(hostContext).apply {
                        text = "${idx + 1}. ${compactStepLabel(step)}"
                        setTextColor(Color.parseColor(primaryTextHex))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    }
                    stepRow.addView(
                        stepLabel,
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    )

                    val delStepBtn = TextView(hostContext).apply {
                        text = "×"
                        gravity = Gravity.CENTER
                        setTextColor(Color.parseColor(dangerHex))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                        typeface = Typeface.DEFAULT_BOLD
                        setPadding(dp(8), dp(2), dp(8), dp(2))
                        setOnClickListener {
                            removeStep(appContext, step.id)
                        }
                    }
                    stepRow.addView(delStepBtn)

                    listCol.addView(
                        stepRow,
                        LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply {
                            bottomMargin = dp(4)
                        }
                    )
                }

                scroll.addView(listCol)
                val maxListHeight = dp(136)
                root.addView(
                    scroll,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        maxListHeight.coerceAtMost(dp(36 + steps.size * 38))
                    )
                )
            }
        }

        val widthPx = (hostContext.resources.displayMetrics.widthPixels * 0.90f)
            .toInt()
            .coerceAtMost(dp(400))

        val needsKeyboard = activeInlineEditor == InlineEditor.WAIT ||
            activeInlineEditor == InlineEditor.TEXT ||
            activeInlineEditor == InlineEditor.CHECKER
        val baseFlags = if (needsKeyboard) {
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }

        val params = (panelParams ?: WindowManager.LayoutParams(
            widthPx,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            baseFlags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = dp(48)
        }).apply {
            width = widthPx
            flags = baseFlags
        }
        panelParams = params

        attachDragTouch(headerRow, wm, params, root)

        runCatching {
            wm.addView(root, params)
            activeView = root
            focusableInput1?.clearFocus()
            focusableInput2?.clearFocus()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showEdgeToEdgeCaptureOverlay(
        appContext: Context,
        hostContext: Context,
        wm: WindowManager,
        overlayType: Int,
        mode: CaptureMode,
        onComplete: () -> Unit
    ) {
        val density = hostContext.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        var rawX1: Float? = null
        var rawY1: Float? = null
        var rawX2: Float? = null
        var rawY2: Float? = null
        var swipeStartMs = 0L
        var captured = false
        val screenLoc = IntArray(2)

        val canvasView = object : View(hostContext) {
            private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#EE4D2D")
                style = Paint.Style.STROKE
                strokeWidth = dp(3).toFloat()
            }
            private val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = dp(2).toFloat()
            }
            private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FF6633")
                style = Paint.Style.FILL
            }
            private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#EE4D2D")
                style = Paint.Style.STROKE
                strokeWidth = dp(4).toFloat()
                strokeCap = Paint.Cap.ROUND
            }
            private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F2141414")
                style = Paint.Style.FILL
            }
            private val badgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#EE4D2D")
                style = Paint.Style.STROKE
                strokeWidth = dp(2).toFloat()
            }
            private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 13.5f * hostContext.resources.displayMetrics.scaledDensity
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }

            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val sx = rawX1 ?: return
                val sy = rawY1 ?: return
                getLocationOnScreen(screenLoc)
                val ox = screenLoc[0].toFloat()
                val oy = screenLoc[1].toFloat()

                val x1 = sx - ox
                val y1 = sy - oy
                val radius = dp(22).toFloat()

                if (mode == CaptureMode.TAP) {
                    canvas.drawCircle(x1, y1, radius, ringPaint)
                    canvas.drawLine(x1 - radius * 1.4f, y1, x1 + radius * 1.4f, y1, crossPaint)
                    canvas.drawLine(x1, y1 - radius * 1.4f, x1, y1 + radius * 1.4f, crossPaint)
                    canvas.drawCircle(x1, y1, dp(5).toFloat(), dotPaint)

                    val label = "(${sx.roundToInt()}, ${sy.roundToInt()})"
                    drawCoordBadge(canvas, x1, y1, label)
                } else {
                    val ex = (rawX2 ?: sx) - ox
                    val ey = (rawY2 ?: sy) - oy
                    canvas.drawCircle(x1, y1, dp(8).toFloat(), dotPaint)
                    canvas.drawCircle(x1, y1, dp(14).toFloat(), ringPaint)
                    if (hypot((ex - x1).toDouble(), (ey - y1).toDouble()) > dp(8)) {
                        canvas.drawLine(x1, y1, ex, ey, linePaint)
                        drawArrowHead(canvas, x1, y1, ex, ey, dp(14).toFloat())
                    }
                    canvas.drawCircle(ex, ey, dp(10).toFloat(), ringPaint)

                    val endRawX = (rawX2 ?: sx).roundToInt()
                    val endRawY = (rawY2 ?: sy).roundToInt()
                    val label = "(${sx.roundToInt()},${sy.roundToInt()})→($endRawX,$endRawY)"
                    drawCoordBadge(canvas, ex, ey, label)
                }
            }

            private fun drawArrowHead(
                canvas: Canvas,
                x1: Float,
                y1: Float,
                x2: Float,
                y2: Float,
                headLen: Float
            ) {
                val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
                val a1 = angle - Math.PI / 6
                val a2 = angle + Math.PI / 6
                val path = Path().apply {
                    moveTo(x2, y2)
                    lineTo((x2 - headLen * cos(a1)).toFloat(), (y2 - headLen * sin(a1)).toFloat())
                    moveTo(x2, y2)
                    lineTo((x2 - headLen * cos(a2)).toFloat(), (y2 - headLen * sin(a2)).toFloat())
                }
                canvas.drawPath(path, linePaint)
            }

            private fun drawCoordBadge(canvas: Canvas, anchorX: Float, anchorY: Float, label: String) {
                val textWidth = textPaint.measureText(label)
                val boxLeft = (anchorX - textWidth / 2f - dp(12))
                    .coerceIn(dp(8).toFloat(), (width - textWidth - dp(32)).coerceAtLeast(dp(8).toFloat()))
                val boxTop = (anchorY - dp(68)).coerceAtLeast(dp(48).toFloat())
                val boxRight = boxLeft + textWidth + dp(24)
                val boxBottom = boxTop + dp(32)
                canvas.drawRoundRect(
                    boxLeft,
                    boxTop,
                    boxRight,
                    boxBottom,
                    dp(10).toFloat(),
                    dp(10).toFloat(),
                    badgeBgPaint
                )
                canvas.drawRoundRect(
                    boxLeft,
                    boxTop,
                    boxRight,
                    boxBottom,
                    dp(10).toFloat(),
                    dp(10).toFloat(),
                    badgeBorderPaint
                )
                canvas.drawText(label, boxLeft + dp(12), boxTop + dp(21), textPaint)
            }
        }

        val container = FrameLayout(hostContext).apply {
            setBackgroundColor(Color.argb(40, 20, 20, 20))
            addView(
                canvasView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }

        val topBanner = LinearLayout(hostContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EB141414"))
                cornerRadius = dp(24).toFloat()
                setStroke(dp(2), Color.parseColor("#EE4D2D"))
            }
        }

        val hintText = TextView(hostContext).apply {
            text = if (mode == CaptureMode.TAP) {
                appContext.getString(R.string.overlay_touch_tap)
            } else {
                appContext.getString(R.string.overlay_touch_swipe)
            }
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, dp(10), 0)
        }

        val cancelChip = TextView(hostContext).apply {
            text = appContext.getString(R.string.action_cancel)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EE4D2D"))
                cornerRadius = dp(16).toFloat()
            }
            setOnClickListener {
                removeCaptureViewImmediate()
                onComplete()
            }
        }

        topBanner.addView(hintText)
        topBanner.addView(cancelChip)

        container.addView(
            topBanner,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply {
                topMargin = dp(48)
            }
        )

        container.setOnTouchListener { _, event ->
            if (captured) return@setOnTouchListener true
            val rx = event.rawX.roundToInt().coerceAtLeast(0).toFloat()
            val ry = event.rawY.roundToInt().coerceAtLeast(0).toFloat()

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    rawX1 = rx
                    rawY1 = ry
                    rawX2 = rx
                    rawY2 = ry
                    swipeStartMs = System.currentTimeMillis()
                    hintText.text = if (mode == CaptureMode.TAP) {
                        appContext.getString(R.string.overlay_aim_label, rx.roundToInt(), ry.roundToInt())
                    } else {
                        appContext.getString(R.string.overlay_swipe_start, rx.roundToInt(), ry.roundToInt())
                    }
                    canvasView.invalidate()
                }
                MotionEvent.ACTION_MOVE -> {
                    if (mode == CaptureMode.TAP) {
                        rawX1 = rx
                        rawY1 = ry
                        hintText.text = appContext.getString(R.string.overlay_release_tap, rx.roundToInt(), ry.roundToInt())
                    } else {
                        rawX2 = rx
                        rawY2 = ry
                        hintText.text = appContext.getString(R.string.overlay_swipe_end, rx.roundToInt(), ry.roundToInt())
                    }
                    canvasView.invalidate()
                }
                MotionEvent.ACTION_UP -> {
                    captured = true
                    val nextIndex = (latestFlow?.orderedSteps?.size ?: 0) + 1
                    val stepToSave = if (mode == CaptureMode.TAP) {
                        val x = rx.roundToInt()
                        val y = ry.roundToInt()
                        rawX1 = rx
                        rawY1 = ry
                        hintText.text = appContext.getString(R.string.overlay_added_tap, x, y)
                        StepEntity(
                            tapFlowId = activeTapFlowId,
                            title = "Tap #$nextIndex",
                            type = StepType.TAP,
                            x1 = x,
                            y1 = y
                        )
                    } else {
                        val sx = (rawX1 ?: rx).roundToInt()
                        val sy = (rawY1 ?: ry).roundToInt()
                        val ex = rx.roundToInt()
                        val ey = ry.roundToInt()
                        val duration = (System.currentTimeMillis() - swipeStartMs).coerceIn(220L, 1800L)
                        rawX2 = rx
                        rawY2 = ry
                        hintText.text = appContext.getString(R.string.overlay_added_swipe, sx, sy, ex, ey)
                        StepEntity(
                            tapFlowId = activeTapFlowId,
                            title = "Swipe #$nextIndex",
                            type = StepType.SWIPE,
                            x1 = sx,
                            y1 = sy,
                            x2 = ex,
                            y2 = ey,
                            durationMs = duration
                        )
                    }
                    canvasView.invalidate()
                    appendStep(appContext, stepToSave) {
                        mainHandler.postDelayed({
                            removeCaptureViewImmediate()
                            onComplete()
                        }, 240L)
                    }
                }
            }
            true
        }

        val params = CoordinatePickerOverlay.createEdgeToEdgeOverlayParams(overlayType)
        runCatching {
            wm.addView(container, params)
            captureOverlayView = container
        }
    }

    private fun appendStep(
        appContext: Context,
        step: StepEntity,
        onSaved: (() -> Unit)? = null
    ) {
        val flowId = activeTapFlowId
        if (flowId == 0L) return
        scope?.launch {
            withContext(Dispatchers.IO) {
                AppDatabase.getInstance(appContext).tapFlowDao().appendStepToFlow(flowId, step)
            }
            onSaved?.invoke()
        }
    }

    private fun removeStep(appContext: Context, stepId: Long) {
        val flowId = activeTapFlowId
        if (flowId == 0L) return
        scope?.launch {
            withContext(Dispatchers.IO) {
                AppDatabase.getInstance(appContext).tapFlowDao().removeStepFromFlow(flowId, stepId)
            }
        }
    }

    private fun createHeaderChip(
        context: Context,
        label: String,
        bgHex: String,
        fgHex: String,
        onClick: () -> Unit
    ): TextView {
        val density = context.resources.displayMetrics.density
        return TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor(fgHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = 10f * density
            }
            setOnClickListener { onClick() }
        }
    }

    private fun createActionPill(
        context: Context,
        label: String,
        bgHex: String,
        fgHex: String,
        onClick: () -> Unit
    ): TextView {
        val density = context.resources.displayMetrics.density
        return TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor(fgHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = 10f * density
            }
            setOnClickListener { onClick() }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragTouch(
        dragHandle: View,
        wm: WindowManager,
        params: WindowManager.LayoutParams,
        layoutToMove: View
    ) {
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        dragHandle.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).roundToInt()
                    params.y = initialY + (event.rawY - initialTouchY).roundToInt()
                    runCatching { wm.updateViewLayout(layoutToMove, params) }
                    true
                }
                else -> false
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragOrClickTouch(
        targetView: View,
        wm: WindowManager,
        params: WindowManager.LayoutParams,
        onClick: () -> Unit
    ) {
        val touchSlop = ViewConfiguration.get(targetView.context).scaledTouchSlop
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        targetView.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - initialTouchX
                    val dy = event.rawY - initialTouchY
                    if (hypot(dx.toDouble(), dy.toDouble()) > touchSlop) {
                        moved = true
                    }
                    params.x = initialX + dx.roundToInt()
                    params.y = initialY + dy.roundToInt()
                    runCatching { wm.updateViewLayout(targetView, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        onClick()
                    }
                    true
                }
                else -> false
            }
        }
    }
}
