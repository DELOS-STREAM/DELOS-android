package com.limelight.shell.companion

import androidx.compose.runtime.Composable

/** A desktop has no motor to feel the touchpad with. */
@Composable
internal fun rememberTouchHaptics(): TouchHaptics = NoTouchHaptics
