package com.limelight.shell.xbox

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.limelight.BuildConfig

/** Whether this version ships XBOX console play. While it is false, nothing in a release build shows, mentions or reaches it. */
private const val XBOX_SHIPS = false

/** Whether the app offers XBOX console play: [XBOX_SHIPS], or a debug build in which a tester turned it on ([XboxDebug]). */
internal val XBOX_SUPPORTED: Boolean get() = XBOX_SHIPS || BuildConfig.DEBUG && XboxDebug.on

/**
 * Whether the XBOX side has its Game Pass card. The cloud does not work yet, so only debug builds have it (owner, 2026-12-27): a release
 * never shows a card without a function, and while this is false nothing mentions the cloud and its slot takes no room.
 */
internal val XBOX_CLOUD_SUPPORTED: Boolean get() = BuildConfig.DEBUG

/** Debug builds: XBOX console play for this run of the app (Settings → About, or `--ez preview_xbox true`); off at every start. */
internal object XboxDebug {
    var on by mutableStateOf(false)
}
