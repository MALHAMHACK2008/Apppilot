package com.apppilot.ai.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class AppPilotAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString().orEmpty()
        if (pkg.isNotEmpty()) {
            lastPackageName = pkg
        }
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) {
            val root = rootInActiveWindow ?: return
            lastScreenSnapshot = buildSnapshot(root, maxItems = 45)
        }
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    private fun buildSnapshot(node: AccessibilityNodeInfo?, maxItems: Int): String {
        if (node == null) return ""
        val lines = mutableListOf<String>()

        fun traverse(current: AccessibilityNodeInfo?) {
            if (current == null || lines.size >= maxItems) return
            val text = current.text?.toString()?.trim().orEmpty()
            val desc = current.contentDescription?.toString()?.trim().orEmpty()
            val clickable = if (current.isClickable) " [قابل للنقر]" else ""
            val editable = if (current.isEditable) " [حقل إدخال]" else ""

            val label = when {
                text.isNotEmpty() -> text
                desc.isNotEmpty() -> desc
                else -> ""
            }
            if (label.isNotEmpty() && (current.isVisibleToUser || current.isClickable)) {
                lines.add("- $label$clickable$editable")
            }
            for (i in 0 until current.childCount) {
                traverse(current.getChild(i))
            }
        }

        traverse(node)
        return lines.distinct().joinToString("\n")
    }

    companion object {
        @Volatile
        var instance: AppPilotAccessibilityService? = null

        @Volatile
        var lastPackageName: String = ""

        @Volatile
        var lastScreenSnapshot: String = ""

        fun isEnabled(): Boolean = instance != null
    }
}
