package com.limelight.shell.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.limelight.shell.Screen

/** The touch controls: nothing on DELOS for Linux, which has not ported DELOS Geranos (an Android view). */
@Composable
@Suppress("UNUSED_PARAMETER")
internal fun OscPreviewControls(settings: Screen, modifier: Modifier) = Unit
