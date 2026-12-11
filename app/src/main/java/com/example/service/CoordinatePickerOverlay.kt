package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.example.MainActivity
import kotlin.math.roundToInt

object CoordinatePickerOverlay {

    private var windowManager: WindowManager? = null
    private var activeView: View? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    fun canLaunchOverlay(context: Context): Boolean {
        return Settings.canDrawOverlays(context) || TapAccessibilityService.instance != null
    }

    /**
     * Launches a two-step overlay:
     * 1) A compact floating pill so the user can navigate to any app/screen.
     * 2) When "Capture" is tapped, expands into an edge-to-edge transparent full-screen overlay
     *    that uses physical screen coordinates (rawX, rawY) matching AccessibilityService.dispatchGesture(),
     *    supports drag-to-aim crosshair precision, saves it via [onPicked], and returns to [MainActivity].
     */
    fun launch(
        context: Context,
        targetLabel: String,
        onPicked: (x: Int, y: Int) -> Unit,
        onCancel: () -> Unit = {}
    ): Boolean {
        val canDraw = Settings.canDrawOverlays(context)
        val accessibilityService = TapAccessibilityService.instance
        if (!canDraw && accessibilityService == null) {
            return false
        }

        mainHandler.post {
            dismissImmediate()

            val useAppOverlay = canDraw
            val hostContext = if (useAppOverlay) context.applicationContext else accessibilityService!!
            val wm = hostContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@post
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

            showFloatingPill(
                context = context.applicationContext,
                hostContext = hostContext,
                wm = wm,
                overlayType = overlayType,
                targetLabel = targetLabel,
                onPicked = onPicked,
                onCancel = onCancel
            )
        }
        return true
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showFloatingPill(
        context: Context,
        hostContext: Context,
        wm: WindowManager,
        overlayType: Int,
        targetLabel: String,
        onPicked: (Int, Int) -> Unit,
        onCancel: () -> Unit
    ) {
        val density = hostContext.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val pill = LinearLayout(hostContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F5141414"))
                cornerRadius = dp(28).toFloat()
                setStroke(dp(2), Color.parseColor("#EE4D2D"))
            }
            elevation = dp(10).toFloat()
        }

        val captureBtn = TextView(hostContext).apply {
            text = hostContext.getString(com.example.R.string.overlay_capture_prefix, targetLabel)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EE4D2D"))
                cornerRadius = dp(20).toFloat()
            }
            setOnClickListener {
                dismissImmediate()
                showFullScreenCaptureOverlay(
                    context = context,
                    hostContext = hostContext,
                    wm = wm,
                    overlayType = overlayType,
                    targetLabel = targetLabel,
                    onPicked = onPicked,
                    onCancel = onCancel
                )
            }
        }

        val cancelBtn = TextView(hostContext).apply {
            text = hostContext.getString(com.example.R.string.action_cancel)
            setTextColor(Color.parseColor("#FFE4DC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(8), dp(8), dp(8))
            setOnClickListener {
                dismissImmediate()
                onCancel()
            }
        }

        pill.addView(captureBtn)
        pill.addView(cancelBtn)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(64)
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        pill.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).roundToInt()
                    params.y = initialY + (event.rawY - initialTouchY).roundToInt()
                    runCatching { wm.updateViewLayout(pill, params) }
                    true
                }
                else -> false
            }
        }

        runCatching {
            wm.addView(pill, params)
            windowManager = wm
            activeView = pill
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showFullScreenCaptureOverlay(
        context: Context,
        hostContext: Context,
        wm: WindowManager,
        overlayType: Int,
        targetLabel: String,
        onPicked: (Int, Int) -> Unit,
        onCancel: () -> Unit
    ) {
        val density = hostContext.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        var rawScreenX: Float? = null
        var rawScreenY: Float? = null
        var hasCaptured = false
        val screenLoc = IntArray(2)

        val reticleView = object : View(hostContext) {
            private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#EE4D2D")
                style = Paint.Style.STROKE
                strokeWidth = dp(3).toFloat()
            }
            private val outerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#88FFAB91")
                style = Paint.Style.STROKE
                strokeWidth = dp(1).toFloat()
            }
            private val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = dp(2).toFloat()
            }
            private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#EE4D2D")
                style = Paint.Style.FILL
            }
            private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F0141414")
                style = Paint.Style.FILL
            }
            private val badgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#EE4D2D")
                style = Paint.Style.STROKE
                strokeWidth = dp(2).toFloat()
            }
            private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 14f * hostContext.resources.displayMetrics.scaledDensity
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }

            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val rx = rawScreenX ?: return
                val ry = rawScreenY ?: return
                getLocationOnScreen(screenLoc)
                val drawX = rx - screenLoc[0]
                val drawY = ry - screenLoc[1]

                val radius = dp(24).toFloat()
                canvas.drawCircle(drawX, drawY, radius + dp(6), outerRingPaint)
                canvas.drawCircle(drawX, drawY, radius, ringPaint)
                canvas.drawLine(drawX - radius * 1.5f, drawY, drawX + radius * 1.5f, drawY, crossPaint)
                canvas.drawLine(drawX, drawY - radius * 1.5f, drawX, drawY + radius * 1.5f, crossPaint)
                canvas.drawCircle(drawX, drawY, dp(5).toFloat(), dotPaint)

                val label = "(${rx.roundToInt()}, ${ry.roundToInt()})"
                val textWidth = textPaint.measureText(label)
                val boxLeft = (drawX - textWidth / 2f - dp(12))
                    .coerceIn(dp(8).toFloat(), (width - textWidth - dp(32)).coerceAtLeast(dp(8).toFloat()))
                val boxTop = (drawY - dp(72)).coerceAtLeast(dp(48).toFloat())
                val boxRight = boxLeft + textWidth + dp(24)
                val boxBottom = boxTop + dp(34)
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
                canvas.drawText(label, boxLeft + dp(12), boxTop + dp(22), textPaint)
            }
        }

        val container = FrameLayout(hostContext).apply {
            setBackgroundColor(Color.argb(40, 20, 20, 20))
            addView(
                reticleView,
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
            text = hostContext.getString(com.example.R.string.overlay_aim_for, targetLabel)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, dp(10), 0)
        }

        val cancelChip = TextView(hostContext).apply {
            text = hostContext.getString(com.example.R.string.action_cancel)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EE4D2D"))
                cornerRadius = dp(16).toFloat()
            }
            setOnClickListener {
                dismissImmediate()
                onCancel()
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
            if (hasCaptured) return@setOnTouchListener true
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    val x = event.rawX.roundToInt().coerceAtLeast(0)
                    val y = event.rawY.roundToInt().coerceAtLeast(0)
                    rawScreenX = x.toFloat()
                    rawScreenY = y.toFloat()
                    hintText.text = hostContext.getString(com.example.R.string.overlay_release_capture, x, y)
                    reticleView.invalidate()
                }
                MotionEvent.ACTION_UP -> {
                    val x = event.rawX.roundToInt().coerceAtLeast(0)
                    val y = event.rawY.roundToInt().coerceAtLeast(0)
                    rawScreenX = x.toFloat()
                    rawScreenY = y.toFloat()
                    reticleView.invalidate()
                    hasCaptured = true
                    hintText.text = hostContext.getString(com.example.R.string.overlay_saved_coord, x, y)
                    mainHandler.postDelayed({
                        dismissImmediate()
                        onPicked(x, y)
                        val reopenIntent = Intent(context, MainActivity::class.java).apply {
                            addFlags(
                                Intent.FLAG_ACTIVITY_NEW_TASK or
                                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                            )
                        }
                        runCatching { context.startActivity(reopenIntent) }
                    }, 280L)
                }
            }
            true
        }

        val params = createEdgeToEdgeOverlayParams(overlayType)

        runCatching {
            wm.addView(container, params)
            windowManager = wm
            activeView = container
        }
    }

    internal fun createEdgeToEdgeOverlayParams(overlayType: Int): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
            }
        }
    }

    fun dismiss() {
        mainHandler.post { dismissImmediate() }
    }

    private fun dismissImmediate() {
        val view = activeView ?: return
        runCatching {
            windowManager?.removeViewImmediate(view)
        }
        activeView = null
        windowManager = null
    }
}
