package com.limelight.shell.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.accessibility.AccessibilityEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which accessibility services Compose's events are for ([followsContent]). */
class QuietAccessibilityTest {
    private val reads = AccessibilityServiceInfo.CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT or AccessibilityServiceInfo.CAPABILITY_CAN_PERFORM_GESTURES

    /** A handheld's launcher that watches which app is in front, though it may read windows too. */
    @Test
    fun aServiceThatWatchesWindowsDoesNot() {
        assertFalse(followsContent(reads, AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_WINDOWS_CHANGED))
        assertFalse(followsContent(reads, 0))
    }

    /** A game assistant without the right to read windows. */
    @Test
    fun aServiceThatMayNotReadDoesNot() = assertFalse(followsContent(0, AccessibilityEvent.TYPES_ALL_MASK))

    /** TalkBack, Switch Access and Voice Access ask for every event, others for the focus, clicks or content alone. */
    @Test
    fun aServiceThatFollowsTheScreenDoes() {
        assertTrue(followsContent(reads, AccessibilityEvent.TYPES_ALL_MASK))
        assertTrue(followsContent(reads, AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED))
        assertTrue(followsContent(reads, AccessibilityEvent.TYPE_VIEW_FOCUSED))
        assertTrue(followsContent(reads, AccessibilityEvent.TYPE_VIEW_CLICKED or AccessibilityEvent.TYPE_WINDOWS_CHANGED))
    }
}
