package com.example

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class PurityAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!PreferencesManager.isProtectionEnabled(this)) {
            return
        }

        // Catch text change events in any window/view
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) {
            // Retrieve event source, fallback to current active focused editor
            val source = event.source ?: try {
                findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            } catch (e: Exception) {
                null
            } ?: return

            try {
                if (source.isEditable) {
                    processEditableNode(source)
                }
            } catch (e: Exception) {
                Log.e("PurityService", "Error during active text filtering", e)
            } finally {
                try {
                    source.recycle()
                } catch (e: Exception) {
                    // Node recycling exception or already released by OS
                }
            }
        }
    }

    private fun processEditableNode(source: AccessibilityNodeInfo) {
        val rawText = source.text ?: return
        val currentText = rawText.toString()
        if (currentText.isEmpty()) return

        val blockedWords = PreferencesManager.getBlockedWords(this)
        val caseInsensitive = PreferencesManager.isCaseInsensitive(this)
        val replacement = PreferencesManager.getReplacementText(this)

        var hasMatch = false
        var cleanText = currentText

        for (word in blockedWords) {
            if (word.isEmpty()) continue

            if (caseInsensitive) {
                // Perform robust, case-insensitive regex substitution
                val regex = Regex(Regex.escape(word), RegexOption.IGNORE_CASE)
                if (cleanText.contains(regex)) {
                    hasMatch = true
                    cleanText = cleanText.replace(regex, replacement)
                }
            } else {
                // Exact match case substitution
                if (cleanText.contains(word)) {
                    hasMatch = true
                    cleanText = cleanText.replace(word, replacement)
                }
            }
        }

        // Only commit updates if text actually contains blocked phrases (prevents infinite loop!)
        if (hasMatch && cleanText != currentText) {
            synchronized(this) {
                val arguments = Bundle()
                arguments.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, cleanText)
                
                val setSuccess = source.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)
                if (setSuccess) {
                    // Position cursor to the end of the new text sequence to keep typing seamless
                    val selectionArgs = Bundle()
                    selectionArgs.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, cleanText.length)
                    selectionArgs.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, cleanText.length)
                    source.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selectionArgs)
                }
            }
        }
    }

    override fun onInterrupt() {
        Log.w("PurityService", "Purity Lock service interrupted by operating system")
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.i("PurityService", "Purity Lock active shielding fully integrated and operational")
    }
}
