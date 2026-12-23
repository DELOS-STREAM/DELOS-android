package com.limelight.shell.companion

import androidx.compose.runtime.Composable

/** The keyboard of the stream. */
@Composable
internal fun KeyboardPage(state: CompanionState.Stream) {
    TypingContent(state, onMenu = {})
}
