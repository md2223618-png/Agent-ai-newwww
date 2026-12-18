package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.AgentApplication
import com.example.data.local.ActionLogEntity
import com.example.model.DeviceAction
import com.example.model.EdgeGlowMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class AgentAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        AgentRuntimeBus.setAccessibilityConnected(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Screen context is queried on demand so we avoid idle CPU overhead.
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) instance = null
        AgentRuntimeBus.setAccessibilityConnected(false)
    }

    fun extractScreenContext(): String {
        val root = rootInActiveWindow ?: return ""
        val sb = StringBuilder()
        sb.appendLine("ActivePackage: ${root.packageName ?: "unknown"}")
        val metrics = resources.displayMetrics
        sb.appendLine("ScreenSize: ${metrics.widthPixels}x${metrics.heightPixels}")
        var count = 0
        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || count >= 55) return
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val clickable = node.isClickable
            val editable = node.isEditable
            if (text.isNotEmpty() || desc.isNotEmpty() || clickable || editable) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                val label = text.ifEmpty { desc }
                if (label.isNotEmpty() || editable) {
                    val flags = buildList {
                        if (clickable) add("click")
                        if (editable) add("input")
                        if (node.isScrollable) add("scroll")
                    }.joinToString(",")
                    sb.appendLine("- \"$label\" [$flags] @(${rect.centerX()},${rect.centerY()})")
                    count++
                }
            }
            for (i in 0 until node.childCount) {
                traverse(node.getChild(i), depth + 1)
                if (count >= 55) break
            }
        }
        traverse(root, 0)
        return sb.toString()
    }

    suspend fun captureScreenSnapshot(): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return suspendCancellableCoroutine { cont ->
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val hardwareBuffer = screenshot.hardwareBuffer
                        val wrapped = Bitmap.wrapHardwareBuffer(hardwareBuffer, screenshot.colorSpace)
                        val softwareCopy = wrapped?.copy(Bitmap.Config.ARGB_8888, false)
                        hardwareBuffer.close()
                        cont.resume(softwareCopy)
                    }

                    override fun onFailure(errorCode: Int) {
                        cont.resume(null)
                    }
                }
            )
        }
    }

    fun executeAction(action: DeviceAction): String {
        AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.ACTION, autoOffMs = 2400L)
        val result: Pair<Boolean, String> = when (action.type.lowercase()) {
            "open_app" -> openAppByName(action.target)
            "tap_text" -> clickNodeByText(action.target)
            "tap_xy" -> performTap(action.x, action.y)
            "scroll_down" -> performScroll(forward = true)
            "scroll_up" -> performScroll(forward = false)
            "type_text" -> setTextOnFocusedNode(action.text.ifBlank { action.target })
            "go_back" -> performGlobalAction(GLOBAL_ACTION_BACK) to "Navigated back"
            "go_home" -> performGlobalAction(GLOBAL_ACTION_HOME) to "Returned to home screen"
            "open_recents" -> performGlobalAction(GLOBAL_ACTION_RECENTS) to "Opened recent apps"
            "open_notifications" -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) to "Opened notification shade"
            "take_screenshot" -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT) to "Triggered system screenshot"
                } else {
                    false to "System screenshot requires Android 9+"
                }
            }
            "open_url" -> openUrl(action.target)
            "dial_number" -> dialPhoneNumber(action.target)
            "set_alarm" -> setAlarm(action.target, action.text)
            else -> false to "Unsupported action: ${action.type}"
        }

        serviceScope.launch {
            AgentApplication.instance.database.agentDao().insertActionLog(
                ActionLogEntity(
                    actionType = action.type,
                    target = action.target.ifBlank { action.text },
                    resultStatus = result.second,
                    succeeded = result.first
                )
            )
        }
        return result.second
    }

    private fun openAppByName(appName: String): Pair<Boolean, String> {
        if (appName.isBlank()) return false to "No app name specified"
        val pm = packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }
        val query = appName.trim().lowercase()
        val match = apps.firstOrNull { info ->
            val label = info.loadLabel(pm).toString().lowercase()
            label == query || label.contains(query) || info.activityInfo.packageName.lowercase().contains(query)
        } ?: return false to "App '$appName' not found on device"

        val launchIntent = pm.getLaunchIntentForPackage(match.activityInfo.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return false to "Cannot launch ${match.loadLabel(pm)}"

        startActivity(launchIntent)
        return true to "Opened ${match.loadLabel(pm)}"
    }

    private fun clickNodeByText(target: String): Pair<Boolean, String> {
        val root = rootInActiveWindow ?: return false to "No active screen window"
        if (target.isBlank()) return false to "No tap target provided"
        val lowerTarget = target.trim().lowercase()

        fun findMatch(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
            if (node == null) return null
            val t = node.text?.toString()?.lowercase().orEmpty()
            val d = node.contentDescription?.toString()?.lowercase().orEmpty()
            if (t.contains(lowerTarget) || d.contains(lowerTarget)) {
                return node
            }
            for (i in 0 until node.childCount) {
                val found = findMatch(node.getChild(i))
                if (found != null) return found
            }
            return null
        }

        val node = findMatch(root) ?: return false to "Could not find '$target' on screen"
        var clickableNode: AccessibilityNodeInfo? = node
        while (clickableNode != null && !clickableNode.isClickable) {
            clickableNode = clickableNode.parent
        }
        if (clickableNode != null && clickableNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true to "Tapped '$target'"
        }
        val rect = Rect()
        node.getBoundsInScreen(rect)
        return performTap(rect.centerX().toFloat(), rect.centerY().toFloat())
    }

    private fun performTap(x: Float, y: Float): Pair<Boolean, String> {
        if (x < 0f || y < 0f) return false to "Invalid tap coordinates"
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val ok = dispatchGesture(gesture, null, null)
        return ok to if (ok) "Tapped at (${x.toInt()}, ${y.toInt()})" else "Tap gesture failed"
    }

    private fun performScroll(forward: Boolean): Pair<Boolean, String> {
        val metrics = resources.displayMetrics
        val cx = metrics.widthPixels / 2f
        val startY = if (forward) metrics.heightPixels * 0.72f else metrics.heightPixels * 0.28f
        val endY = if (forward) metrics.heightPixels * 0.25f else metrics.heightPixels * 0.75f
        val path = Path().apply {
            moveTo(cx, startY)
            lineTo(cx, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 260L)
        val ok = dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
        return ok to if (forward) "Scrolled down" else "Scrolled up"
    }

    private fun setTextOnFocusedNode(text: String): Pair<Boolean, String> {
        val root = rootInActiveWindow ?: return false to "No active screen window"
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        val targetNode = focused ?: findFirstEditable(root)
        ?: return false to "No editable text field found on screen"

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = targetNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        return ok to if (ok) "Typed text into active field" else "Could not type into field"
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable) return node
        for (i in 0 until node.childCount) {
            val found = findFirstEditable(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    private fun openUrl(rawUrl: String): Pair<Boolean, String> {
        val formatted = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) rawUrl else "https://$rawUrl"
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(formatted)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
            true to "Opened $formatted"
        } catch (e: Exception) {
            false to "Failed to open URL: ${e.message}"
        }
    }

    private fun dialPhoneNumber(number: String): Pair<Boolean, String> {
        if (number.isBlank()) return false to "No phone number specified"
        return try {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
            true to "Opened dialer for $number"
        } catch (e: Exception) {
            false to "Could not open dialer"
        }
    }

    private fun setAlarm(timeStr: String, label: String): Pair<Boolean, String> {
        val parts = timeStr.split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull() ?: 7
        val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
                putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
                if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
            true to "Opening alarm for %02d:%02d".format(hour, minute)
        } catch (e: Exception) {
            false to "Could not open Clock alarm intent"
        }
    }

    companion object {
        @Volatile
        var instance: AgentAccessibilityService? = null
            private set

        fun executeOrFallbackIntent(
            context: android.content.Context,
            action: DeviceAction
        ): String {
            val service = instance
            if (service != null) {
                return service.executeAction(action)
            }
            // Fallback for intents that don't strictly require Accessibility
            return when (action.type.lowercase()) {
                "open_app" -> {
                    val pm = context.packageManager
                    val mainIntent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
                    val apps = pm.queryIntentActivities(mainIntent, 0)
                    val q = action.target.trim().lowercase()
                    val match = apps.firstOrNull {
                        it.loadLabel(pm).toString().lowercase().contains(q)
                    }
                    val launch = match?.let { pm.getLaunchIntentForPackage(it.activityInfo.packageName) }
                    if (launch != null) {
                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(launch)
                        "Opened ${match.loadLabel(pm)}"
                    } else {
                        "Enable Accessibility in Powers to control apps"
                    }
                }
                "open_url" -> {
                    val url = if (action.target.startsWith("http")) action.target else "https://${action.target}"
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    "Opened $url"
                }
                "dial_number" -> {
                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${action.target}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    "Opened dialer for ${action.target}"
                }
                else -> "Enable Accessibility Service in Powers to run '${action.type}'"
            }
        }
    }
}
