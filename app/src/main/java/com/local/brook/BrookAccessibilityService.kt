package com.local.brook

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Minimal, strictly scoped AccessibilityService used ONLY to insert dictated text
 * at the active cursor when the user finishes speaking via the Floating Bubble.
 *
 * Privacy guarantees:
 * - Does NOT log keystrokes, monitor notifications, or read screen content in the background.
 * - Explicitly refuses to read or write password fields (node.isPassword == true).
 * - Only inspects the single focused input node at the exact moment text is committed.
 */
class BrookAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        private var instance: BrookAccessibilityService? = null

        fun isEnabled(): Boolean = instance != null

        /**
         * Inserts [text] directly at the current cursor position in the active app.
         * Returns true if inserted into a focused text field, false otherwise.
         */
        fun insertTextAtCursor(context: Context, text: String): Boolean {
            val service = instance ?: return false
            return service.performInsert(context, text)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally empty: Brook never monitors or logs events in the background.
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (instance === this) {
            instance = null
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    private fun performInsert(context: Context, text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        try {
            // Hard security guard: never interact with password fields
            if (focused.isPassword) {
                return false
            }
            if (!focused.isEditable) {
                return false
            }

            // Prefer ACTION_SET_TEXT with clean cursor-position splicing when supported
            val existing = focused.text?.toString().orEmpty()
            val hint = focused.hintText?.toString().orEmpty()
            val effectiveExisting = if (existing == hint && focused.isShowingHintText) "" else existing

            val selStart = focused.textSelectionStart
            val selEnd = focused.textSelectionEnd

            val (newText, newCursor) = if (selStart >= 0 && selEnd >= selStart && selEnd <= effectiveExisting.length) {
                val before = effectiveExisting.substring(0, selStart)
                val after = effectiveExisting.substring(selEnd)
                val needsLeadingSpace = before.isNotEmpty() && !before.last().isWhitespace()
                val inserted = if (needsLeadingSpace) " $text" else text
                Pair(before + inserted + after, before.length + inserted.length)
            } else {
                val needsLeadingSpace = effectiveExisting.isNotEmpty() && !effectiveExisting.last().isWhitespace()
                val inserted = if (needsLeadingSpace) " $text" else text
                val combined = effectiveExisting + inserted
                Pair(combined, combined.length)
            }

            val setArgs = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, newText)
            }
            if (focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, setArgs)) {
                val selArgs = Bundle().apply {
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, newCursor)
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, newCursor)
                }
                focused.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selArgs)
                return true
            }

            // Fallback for WebViews / custom editors (e.g. Chrome, Slack, Notion): paste via clipboard
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            if (cm != null) {
                val previousClip = cm.primaryClip
                cm.setPrimaryClip(ClipData.newPlainText("Brook Dictation", text))
                val pasted = focused.performAction(AccessibilityNodeInfo.ACTION_PASTE)
                if (pasted) {
                    return true
                }
                if (previousClip != null) {
                    cm.setPrimaryClip(previousClip)
                }
            }
            return false
        } catch (_: Throwable) {
            return false
        } finally {
            @Suppress("DEPRECATION")
            focused.recycle()
            @Suppress("DEPRECATION")
            root.recycle()
        }
    }
}
