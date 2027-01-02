package com.limelight.shell.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.View
import android.view.ViewTreeObserver
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import java.lang.reflect.Field

/**
 * Keeps Compose from building its semantics tree for accessibility services that would not hear of it.
 *
 * While any accessibility service is enabled, Compose rebuilds and compares the whole semantics tree several times a
 * second and on every scroll, to send events of what changed. Handheld game assistants (the AYN Odin's "Game Assistant")
 * and launchers enable a service that only listens for window changes, so that work serves nobody; on the Odin it
 * was the largest cost of the main thread after drawing (#113), on the Thor a quarter of it while the library moves.
 * While touch exploration is off and no enabled service both reads windows and asks for an event of a view or its content
 * ([followsContent]), the Compose root's list of enabled services is set to empty, which turns these events off. A screen reader, switch or voice
 * control and everything else that follows a screen's content asks for them and gets the full behaviour. A service that only looks when a window
 * changes still reads the tree: Compose builds it anew when it is asked for. Window state events come from the platform window and are
 * not affected.
 *
 * Compose clears the list itself when accessibility goes on or off and asks the system again, but not when one more service is
 * enabled, so it is looked at again whenever the window gains the focus: enabling a service leaves the window.
 *
 * The list is a private field of Compose (`proguard-rules.pro` keeps it); when the field is missing, nothing changes.
 */
@Composable
fun QuietAccessibility() {
    val view = LocalView.current
    DisposableEffect(view) {
        val manager = view.context.getSystemService(AccessibilityManager::class.java)
        val target = manager?.let { composeServiceList(view) }
        if (target == null) return@DisposableEffect onDispose { }
        val (delegate, field) = target
        var quieted = false
        val quiet = Runnable {
            val now = manager.isEnabled && !manager.isTouchExplorationEnabled &&
                manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).none { followsContent(it.capabilities, it.eventTypes) }
            // null: Compose asks the system
            if (now || quieted) runCatching { field.set(delegate, if (now) emptyList<AccessibilityServiceInfo>() else null) }
            quieted = now
        }
        // Compose's own listeners clear the list on these changes; this runs after them
        val onState = AccessibilityManager.AccessibilityStateChangeListener { view.post(quiet) }
        val onTouch = AccessibilityManager.TouchExplorationStateChangeListener { view.post(quiet) }
        val onWindow = ViewTreeObserver.OnWindowFocusChangeListener { focused -> if (focused) view.post(quiet) }
        manager.addAccessibilityStateChangeListener(onState)
        manager.addTouchExplorationStateChangeListener(onTouch)
        view.viewTreeObserver.addOnWindowFocusChangeListener(onWindow)
        view.post(quiet)
        onDispose {
            view.removeCallbacks(quiet)
            manager.removeAccessibilityStateChangeListener(onState)
            manager.removeTouchExplorationStateChangeListener(onTouch)
            view.viewTreeObserver.removeOnWindowFocusChangeListener(onWindow)
        }
    }
}

/** The events of windows, notifications and gestures: none of them tells what stands in a window or changes there. */
private const val WINDOW_EVENTS = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_WINDOWS_CHANGED or
    AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED or AccessibilityEvent.TYPE_ANNOUNCEMENT or
    AccessibilityEvent.TYPE_TOUCH_INTERACTION_START or AccessibilityEvent.TYPE_TOUCH_INTERACTION_END or
    AccessibilityEvent.TYPE_GESTURE_DETECTION_START or AccessibilityEvent.TYPE_GESTURE_DETECTION_END

/** Whether a service with [capabilities] that asks for [eventTypes] hears of views or their content, which Compose's events are, and may read them. */
internal fun followsContent(capabilities: Int, eventTypes: Int): Boolean =
    capabilities and AccessibilityServiceInfo.CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT != 0 && eventTypes and WINDOW_EVENTS.inv() != 0

/** The Compose root's accessibility delegate and its cached list of enabled services, or null when Compose changed. */
private fun composeServiceList(view: View): Pair<Any, Field>? = runCatching {
    val delegate = view.javaClass.getDeclaredField("composeAccessibilityDelegate").apply { isAccessible = true }.get(view)!!
    val field = delegate.javaClass.getDeclaredField("_enabledServices").apply { isAccessible = true }
    delegate to field
}.getOrNull()
