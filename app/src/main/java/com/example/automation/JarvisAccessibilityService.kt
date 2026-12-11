package com.example.automation

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "JarvisA11yService"

class JarvisAccessibilityService : AccessibilityService() {

    @Volatile
    var currentPackageName: String? = null
        private set

    private val packageHistory = ArrayDeque<String>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
        Log.d(TAG, "JarvisAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (pkg != currentPackageName && !pkg.startsWith("com.android.systemui")) {
            currentPackageName?.let { prev ->
                if (prev != packageName && packageHistory.lastOrNull() != prev) {
                    packageHistory.addLast(prev)
                    if (packageHistory.size > 10) packageHistory.removeFirst()
                }
            }
            currentPackageName = pkg
            _activeAppPackage.value = pkg
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "JarvisAccessibilityService interrupted")
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) {
            instance = null
        }
        _isConnected.value = false
    }

    fun previousNonJarvisPackage(): String? =
        packageHistory.lastOrNull { it != packageName && it != currentPackageName }

    fun clickNodeByTextOrDesc(query: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = findNodeMatching(root) { node ->
            val text = node.text?.toString().orEmpty()
            val desc = node.contentDescription?.toString().orEmpty()
            text.contains(query, ignoreCase = true) || desc.contains(query, ignoreCase = true)
        } ?: return false
        return clickNodeOrParent(target)
    }

    fun clickNodeByViewIdContains(idPart: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = findNodeMatching(root) { node ->
            val viewId = node.viewIdResourceName.orEmpty()
            viewId.contains(idPart, ignoreCase = true)
        } ?: return false
        return clickNodeOrParent(target)
    }

    fun enterTextInFocusedOrEditable(text: String, hintOrIdFilter: String? = null): Boolean {
        val root = rootInActiveWindow ?: return false
        val editable = findNodeMatching(root) { node ->
            val isEditable = node.isEditable || node.className?.toString()?.contains("EditText") == true
            if (!isEditable) return@findNodeMatching false
            if (hintOrIdFilter.isNullOrBlank()) {
                node.isFocused || true
            } else {
                val id = node.viewIdResourceName.orEmpty()
                val hint = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    node.hintText?.toString().orEmpty()
                } else ""
                val desc = node.contentDescription?.toString().orEmpty()
                id.contains(hintOrIdFilter, true) || hint.contains(hintOrIdFilter, true) || desc.contains(hintOrIdFilter, true)
            }
        } ?: return false

        editable.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val setOk = editable.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (setOk && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            editable.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }
        return setOk
    }

    fun scrollScreen(forward: Boolean): Boolean {
        val root = rootInActiveWindow ?: return false
        val scrollable = findNodeMatching(root) { it.isScrollable } ?: return false
        val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        return scrollable.performAction(action)
    }

    fun readScreenSummary(maxItems: Int = 25): List<String> {
        val root = rootInActiveWindow ?: return emptyList()
        val items = mutableListOf<String>()
        collectReadableText(root, items, maxItems)
        return items
    }

    fun screenContainsText(query: String): Boolean {
        val root = rootInActiveWindow ?: return false
        return findNodeMatching(root) { node ->
            val text = node.text?.toString().orEmpty()
            val desc = node.contentDescription?.toString().orEmpty()
            text.contains(query, ignoreCase = true) || desc.contains(query, ignoreCase = true)
        } != null
    }

    fun countVisibleNodes(): Int {
        val root = rootInActiveWindow ?: return 0
        var count = 0
        traverse(root) {
            if (!it.text.isNullOrBlank() || !it.contentDescription.isNullOrBlank()) {
                count++
            }
            false
        }
        return count
    }

    fun goHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)
    fun goBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun openRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)
    fun openQuickSettings(): Boolean = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)

    private fun clickNodeOrParent(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 6) {
            if (current.isClickable) {
                return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            current = current.parent
            depth++
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    private fun findNodeMatching(
        node: AccessibilityNodeInfo,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        if (predicate(node)) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val match = findNodeMatching(child, predicate)
            if (match != null) return match
        }
        return null
    }

    private fun traverse(
        node: AccessibilityNodeInfo,
        visitor: (AccessibilityNodeInfo) -> Boolean
    ): Boolean {
        if (visitor(node)) return true
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (traverse(child, visitor)) return true
        }
        return false
    }

    private fun collectReadableText(
        node: AccessibilityNodeInfo,
        out: MutableList<String>,
        maxItems: Int
    ) {
        if (out.size >= maxItems) return
        val text = node.text?.toString()?.trim()
        val desc = node.contentDescription?.toString()?.trim()
        val value = when {
            !text.isNullOrBlank() -> text
            !desc.isNullOrBlank() -> desc
            else -> null
        }
        if (value != null && value !in out) {
            out.add(value)
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectReadableText(child, out, maxItems)
            if (out.size >= maxItems) break
        }
    }

    companion object {
        @Volatile
        var instance: JarvisAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _activeAppPackage = MutableStateFlow<String?>(null)
        val activeAppPackage: StateFlow<String?> = _activeAppPackage.asStateFlow()
    }
}
