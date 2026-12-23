package com.limelight.shell.companion

import androidx.compose.runtime.Composable

/** The touchpad of the stream: a PC's (cursor, glide, two fingers) or a console's (the DualSense's own, 1:1). */
@Composable
internal fun TouchPage(state: CompanionState.Stream) {
    CompanionMessage(state.gameName.orEmpty(), null)
}
