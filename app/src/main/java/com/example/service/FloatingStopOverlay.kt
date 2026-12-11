package com.example.service

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

object FloatingStopOverlay {

    private var windowManager: WindowManager? = null
    private var rootView: View? = null
    private var statusTextView: TextView? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    fun showOrUpdate(
        context: Context,
        profileName: String,
        stepLabel: String,
        onStopClick: () -> Unit
    ) {
        mainHandler.post {
            val existingText = statusTextView
            if (rootView != null && existingText != null) {
                existingText.text = "$profileName • $stepLabel"
                return@post
            }

            val accessibilityService = TapAccessibilityService.instance
            val useAccessibilityOverlay = accessibilityService != null
            val canDrawOverlays = Settings.canDrawOverlays(context)
            if (!useAccessibilityOverlay && !canDrawOverlays) return@post

            val hostContext = accessibilityService ?: context.applicationContext
            val wm = hostContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@post

            val overlayType = if (useAccessibilityOverlay) {
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    WindowManager.LayoutParams.TYPE_PHONE
                }
            }

            val density = hostContext.resources.displayMetrics.density
            fun dp(v: Int): Int = (v * density).toInt()

            val container = LinearLayout(hostContext).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(8), dp(8), dp(8))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#F0141414"))
                    cornerRadius = dp(24).toFloat()
                    setStroke(dp(2), Color.parseColor("#EE4D2D"))
                }
                elevation = dp(8).toFloat()
            }

            val label = TextView(hostContext).apply {
                text = "$profileName • $stepLabel"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                setPadding(0, 0, dp(10), 0)
            }

            val stopBtn = TextView(hostContext).apply {
                text = hostContext.getString(com.example.R.string.action_stop).uppercase()
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(12), dp(6), dp(12), dp(6))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#EE4D2D"))
                    cornerRadius = dp(16).toFloat()
                }
                setOnClickListener {
                    onStopClick()
                }
            }

            container.addView(label)
            container.addView(stopBtn)

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = dp(48)
            }

            runCatching {
                wm.addView(container, params)
                windowManager = wm
                rootView = container
                statusTextView = label
            }
        }
    }

    fun dismiss() {
        mainHandler.post {
            val view = rootView ?: return@post
            runCatching {
                windowManager?.removeViewImmediate(view)
            }
            rootView = null
            statusTextView = null
            windowManager = null
        }
    }
}
