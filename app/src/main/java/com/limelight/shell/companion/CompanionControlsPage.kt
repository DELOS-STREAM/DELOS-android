package com.limelight.shell.companion

import androidx.compose.runtime.Composable

/** The stream menu's tiles and their sheets ([startSheet]: a debug preview's); [again] counts the taps on the open tab, which lead back to the tiles. */
@Composable
internal fun ControlsPage(state: CompanionState.Stream, startSheet: String?, again: Int) {
    StreamContent(state, startTyping = false, startSheet = startSheet)
}
