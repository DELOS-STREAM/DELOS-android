package com.limelight.shell.side

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.limelight.R
import com.limelight.shell.platform.Intent
import com.limelight.shell.playStationConsoleExtra
import com.limelight.shell.ps.PLAYSTATION_SUPPORTED
import com.limelight.shell.ps.PlayStationBackground
import com.limelight.shell.ps.playStationColors
import com.limelight.shell.ps.playStationStatsColors
import com.limelight.shell.settings.Appearance
import com.limelight.shell.ui.DelosColors
import com.limelight.shell.ui.Symbols
import com.limelight.shell.ui.SystemHues
import com.limelight.shell.ui.delosColors
import com.limelight.shell.ui.overVideo
import com.limelight.shell.xbox.XBOX_CLOUD_SUPPORTED
import com.limelight.shell.xbox.XBOX_SUPPORTED
import com.limelight.shell.xbox.XboxBackground
import com.limelight.shell.xbox.xboxColors

/**
 * The sides of the start screen, from left to right, and everything their looks differ in: the tab's [logo] and [label], the [notice]
 * under the settings pill (a console's is its trademark and non-affiliation notice), the palette ([colors]; over a stream's video
 * [videoColors] and [statsColors]) and the [background]. What a side's screens hold is its own.
 */
enum class PlatformSide(
    val logo: String,
    @StringRes val label: Int,
    @StringRes val notice: Int,
    private val palette: (Appearance, SystemHues?) -> DelosColors,
    private val stats: ((Appearance, SystemHues?) -> DelosColors)? = null,
    /** The side's own background in place of the player's; null: the player's. It fades in over the sides left of it, so it is opaque. */
    internal val background: (@Composable (Appearance, Modifier) -> Unit)? = null,
    /** The [background] is a whole picture of its own: the shell's vignette does not darken it. */
    internal val overVignette: Boolean = false,
    /** Its cards, circles and pills are solid: over a bright picture that moves, glass would carry its lines through every text on them. */
    internal val solidSurfaces: Boolean = false,
    /** What a TV's loader shows for a stream of this side: a console's logo, a gamepad for a game of a PC. */
    val loaderIcon: String = logo,
    /** The face-button shapes fly through the launch tunnel (PlayStation's own elements). */
    val tunnelShapes: Boolean = false,
    /** The device in its lists and on the Companion Screen. */
    val deviceIcon: String,
) {
    /** The PCs, in the palette the player picked. */
    PC(Symbols.DESKTOP_WINDOWS, R.string.ps_mode_pc, R.string.devices_start_notice, ::delosColors,
        loaderIcon = Symbols.SPORTS_ESPORTS, deviceIcon = Symbols.DESKTOP_WINDOWS),

    /** The PlayStation consoles: DELOS in PlayStation blue, always dark. */
    PLAYSTATION(
        Symbols.PLAYSTATION_MARK, R.string.ps_mode_playstation, R.string.ps_notice,
        palette = { _, _ -> playStationColors() }, stats = { _, _ -> playStationStatsColors() },
        background = { appearance, modifier -> PlayStationBackground(appearance.reducedMotion, modifier) },
        tunnelShapes = true, deviceIcon = Symbols.CONSOLE_PS5,
    ),

    /** The XBOX consoles: DELOS in XBOX green, in the player's dark or light theme. */
    XBOX(
        Symbols.XBOX_MARK, R.string.xbox_name, if (XBOX_CLOUD_SUPPORTED) R.string.xbox_notice else R.string.xbox_notice_console,
        palette = { appearance, _ -> xboxColors(appearance.dark) },
        background = { appearance, modifier -> XboxBackground(appearance, modifier) }, overVignette = true,
        solidSurfaces = true, deviceIcon = Symbols.CONSOLE_XBOX,
    );

    fun colors(appearance: Appearance, systemHue: SystemHues?): DelosColors = palette(appearance, systemHue)

    /** What is drawn over a stream's video is dark in every theme ([com.limelight.shell.ui.overVideoColors]). */
    fun videoColors(appearance: Appearance, systemHue: SystemHues?): DelosColors = palette(appearance.copy(dark = true), systemHue).overVideo()

    /** The statistics overlays' colours in a stream of this side. */
    fun statsColors(appearance: Appearance, systemHue: SystemHues?): DelosColors = stats?.invoke(appearance, systemHue) ?: videoColors(appearance, systemHue)

    companion object {
        private val bySwitches = List(4) { bits -> entries.filter { it == PC || it == PLAYSTATION && bits and 1 != 0 || it == XBOX && bits and 2 != 0 } }

        /** The sides a build with these switches has. */
        internal fun shown(playStation: Boolean, xbox: Boolean): List<PlatformSide> = bySwitches[(if (playStation) 1 else 0) or (if (xbox) 2 else 0)]

        /** The sides this app shows now. */
        internal val shown: List<PlatformSide> get() = shown(PLAYSTATION_SUPPORTED, XBOX_SUPPORTED)
    }
}

/** The side the stream started with this intent belongs to. */
internal fun Intent.streamSide(): PlatformSide = if (hasExtra(playStationConsoleExtra)) PlatformSide.PLAYSTATION else PlatformSide.PC
