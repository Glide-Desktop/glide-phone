package org.mindenit.glidephone

import android.view.accessibility.AccessibilityEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CopyDetectorTest {
    private fun copy(type: Int, vararg texts: String) = CopyDetector.looksLikeCopy(type, texts.toList(), "Копіювати")

    @Test
    fun copyButtonsAndCopiedToastsCount() {
        assertTrue(copy(AccessibilityEvent.TYPE_VIEW_CLICKED, "Копіювати"))
        assertTrue(copy(AccessibilityEvent.TYPE_VIEW_CLICKED, "Copy link"))
        assertTrue(copy(AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED, "Скопійовано в буфер обміну"))
        assertTrue(copy(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, "Copied to clipboard"))
    }

    @Test
    fun otherEventsDoNot() {
        assertFalse(copy(AccessibilityEvent.TYPE_VIEW_CLICKED, "Copyright"))
        assertFalse(copy(AccessibilityEvent.TYPE_VIEW_CLICKED, "Надіслати"))
        assertFalse(copy(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED, "Copied"))
    }
}
