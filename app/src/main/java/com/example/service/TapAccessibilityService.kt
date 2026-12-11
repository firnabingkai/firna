package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

class TapAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Used strictly for on-demand gesture dispatch and CLICK_BY_TEXT lookups.
    }

    override fun onInterrupt() {
        ExecutionManager.getInstance(applicationContext).stopExecution()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        ExecutionManager.getInstance(applicationContext).stopExecution()
        FloatingStopOverlay.dismiss()
        instance = null
        _isConnected.value = false
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        ExecutionManager.getInstance(applicationContext).stopExecution()
        FloatingStopOverlay.dismiss()
        instance = null
        _isConnected.value = false
        super.onDestroy()
    }

    suspend fun performTap(x: Int, y: Int): Boolean {
        val safeX = x.coerceAtLeast(0).toFloat()
        val safeY = y.coerceAtLeast(0).toFloat()
        val path = Path().apply {
            moveTo(safeX, safeY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 50L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureSuspend(gesture)
    }

    suspend fun performSwipe(
        x1: Int,
        y1: Int,
        x2: Int,
        y2: Int,
        durationMs: Long
    ): Boolean {
        val safeX1 = x1.coerceAtLeast(0).toFloat()
        val safeY1 = y1.coerceAtLeast(0).toFloat()
        val safeX2 = x2.coerceAtLeast(0).toFloat()
        val safeY2 = y2.coerceAtLeast(0).toFloat()
        val safeDuration = durationMs.coerceIn(10L, 60_000L)
        val path = Path().apply {
            moveTo(safeX1, safeY1)
            lineTo(safeX2, safeY2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, safeDuration)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureSuspend(gesture)
    }

    suspend fun clickByText(query: String, exactMatch: Boolean): Boolean {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return false

        repeat(4) { attempt ->
            val targetBounds = withContext(Dispatchers.Main.immediate) {
                findAndClickNode(trimmed, exactMatch)
            }
            when (targetBounds) {
                is ClickSearchResult.Clicked -> return true
                is ClickSearchResult.TapFallback -> {
                    return performTap(targetBounds.centerX, targetBounds.centerY)
                }
                ClickSearchResult.NotFound -> {
                    if (attempt < 3) delay(250L)
                }
            }
        }
        return false
    }

    suspend fun checkTextExists(query: String, exactMatch: Boolean, timeoutMs: Long): Boolean {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return false

        val deadline = System.currentTimeMillis() + timeoutMs.coerceAtLeast(0L)
        while (true) {
            val found = withContext(Dispatchers.Main.immediate) {
                hasMatchingTextInWindows(trimmed, exactMatch)
            }
            if (found) return true
            val remaining = deadline - System.currentTimeMillis()
            if (remaining <= 0L) return false
            delay(remaining.coerceAtMost(250L))
        }
    }

    suspend fun closeCurrentAppFromRecents(): Boolean {
        val openedRecents = withContext(Dispatchers.Main.immediate) {
            performGlobalAction(GLOBAL_ACTION_RECENTS)
        }
        if (!openedRecents) {
            withContext(Dispatchers.Main.immediate) {
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
            return false
        }

        delay(700L)

        var clearedAll = false
        repeat(2) { attempt ->
            val clearAction = withContext(Dispatchers.Main.immediate) {
                findAndClickClearRecentsButton()
            }
            when (clearAction) {
                is ClickSearchResult.Clicked -> {
                    clearedAll = true
                }
                is ClickSearchResult.TapFallback -> {
                    clearedAll = performTap(clearAction.centerX, clearAction.centerY)
                }
                ClickSearchResult.NotFound -> {
                    if (attempt == 0) delay(250L)
                }
            }
            if (clearedAll) return@repeat
        }

        if (!clearedAll) {
            val metrics = resources.displayMetrics
            val centerX = (metrics.widthPixels / 2).coerceAtLeast(100)
            val startY = (metrics.heightPixels * 0.62f).toInt().coerceAtLeast(200)
            val endY = (metrics.heightPixels * 0.14f).toInt().coerceAtLeast(50)
            performSwipe(centerX, startY, centerX, endY, 220L)
        }

        delay(450L)
        withContext(Dispatchers.Main.immediate) {
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
        return true
    }

    private fun hasMatchingTextInWindows(query: String, exactMatch: Boolean): Boolean {
        val activeRoot = rootInActiveWindow
        if (activeRoot != null && findMatchingNode(activeRoot, query, exactMatch) != null) {
            return true
        }
        val windowList = runCatching { windows }.getOrNull().orEmpty()
        for (window in windowList) {
            val root = runCatching { window.root }.getOrNull() ?: continue
            if (root != activeRoot && findMatchingNode(root, query, exactMatch) != null) {
                return true
            }
        }
        return false
    }

    private fun findAndClickClearRecentsButton(): ClickSearchResult {
        val roots = buildList {
            rootInActiveWindow?.let { add(it) }
            runCatching { windows }.getOrNull().orEmpty().forEach { w ->
                runCatching { w.root }.getOrNull()?.let { r ->
                    if (r !in this) add(r)
                }
            }
        }
        for (root in roots) {
            val target = findClearRecentsNode(root) ?: continue
            var clickable: AccessibilityNodeInfo? = target
            while (clickable != null && !clickable.isClickable) {
                clickable = clickable.parent
            }
            if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return ClickSearchResult.Clicked
            }
            val bounds = Rect()
            target.getBoundsInScreen(bounds)
            if (!bounds.isEmpty && bounds.centerX() >= 0 && bounds.centerY() >= 0) {
                return ClickSearchResult.TapFallback(bounds.centerX(), bounds.centerY())
            }
        }
        return ClickSearchResult.NotFound
    }

    private fun findClearRecentsNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val clearKeywords = listOf(
            "bersihkan",
            "hapus semua",
            "tutup semua",
            "kosongkan",
            "clear all",
            "close all",
            "dismiss all"
        )
        val clearIds = listOf(
            "clear_all",
            "clear_recents",
            "dismiss_all",
            "btn_clear",
            "recents_clear"
        )

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (node.isVisibleToUser) {
                val text = node.text?.toString()?.trim()?.lowercase().orEmpty()
                val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
                val viewId = node.viewIdResourceName?.trim()?.lowercase().orEmpty()

                val matchesText = clearKeywords.any { kw ->
                    text.contains(kw) || desc.contains(kw)
                } || text == "clear" || desc == "clear"
                val matchesId = clearIds.any { id -> viewId.contains(id) }

                if (matchesText || matchesId) {
                    return node
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private sealed interface ClickSearchResult {
        data object Clicked : ClickSearchResult
        data class TapFallback(val centerX: Int, val centerY: Int) : ClickSearchResult
        data object NotFound : ClickSearchResult
    }

    private fun findAndClickNode(query: String, exactMatch: Boolean): ClickSearchResult {
        val root = rootInActiveWindow ?: return ClickSearchResult.NotFound
        val match = findMatchingNode(root, query, exactMatch) ?: return ClickSearchResult.NotFound

        var clickable: AccessibilityNodeInfo? = match
        while (clickable != null && !clickable.isClickable) {
            clickable = clickable.parent
        }

        if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return ClickSearchResult.Clicked
        }

        val bounds = Rect()
        match.getBoundsInScreen(bounds)
        if (!bounds.isEmpty && bounds.centerX() >= 0 && bounds.centerY() >= 0) {
            return ClickSearchResult.TapFallback(bounds.centerX(), bounds.centerY())
        }
        return ClickSearchResult.NotFound
    }

    private fun findMatchingNode(
        root: AccessibilityNodeInfo,
        query: String,
        exactMatch: Boolean
    ): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (node.isVisibleToUser) {
                val text = node.text?.toString()?.trim()
                val desc = node.contentDescription?.toString()?.trim()
                val matched = matchesQuery(text, query, exactMatch) ||
                    matchesQuery(desc, query, exactMatch)
                if (matched) return node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun matchesQuery(candidate: String?, query: String, exactMatch: Boolean): Boolean {
        if (candidate.isNullOrEmpty()) return false
        return if (exactMatch) {
            candidate.equals(query, ignoreCase = true)
        } else {
            candidate.contains(query, ignoreCase = true)
        }
    }

    fun openApp(packageName: String): Boolean {
        val trimmed = packageName.trim()
        if (trimmed.isEmpty()) return false
        return runCatching {
            val launchIntent = packageManager.getLaunchIntentForPackage(trimmed) ?: return false
            launchIntent.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            )
            startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    private suspend fun dispatchGestureSuspend(gesture: GestureDescription): Boolean =
        withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine { continuation ->
                val callback = object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (continuation.isActive) {
                            continuation.resume(true)
                        }
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (continuation.isActive) {
                            continuation.resume(false)
                        }
                    }
                }
                val dispatched = dispatchGesture(gesture, callback, mainHandler)
                if (!dispatched && continuation.isActive) {
                    continuation.resume(false)
                }
            }
        }

    companion object {
        @Volatile
        var instance: TapAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        fun isServiceEnabled(context: Context): Boolean {
            if (_isConnected.value && instance != null) return true
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val expectedComponent = ComponentName(context, TapAccessibilityService::class.java)
            val fullName = expectedComponent.flattenToString()
            val shortName = expectedComponent.flattenToShortString()
            return enabledServices.split(':').any {
                it.equals(fullName, ignoreCase = true) || it.equals(shortName, ignoreCase = true)
            }
        }
    }
}
