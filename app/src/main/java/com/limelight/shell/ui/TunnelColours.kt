package com.limelight.shell.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * What the launch tunnel is painted with, by role ([HyperspaceTunnel]); a side with a world of its own gives its own
 * ([com.limelight.shell.side.PlatformSide.tunnelColours]), every other one wears its theme ([of]). The calm scene of reduced motion and the
 * renderer before Android 13 take the same colours. The shader multiplies each by its gain: light adds up in the tunnel.
 */
@Immutable
class TunnelColours(
    /** Behind everything, and what the clouds and the throat sink into. */
    val ground: Color,
    /** The walls' one tint, the glow of the throat, the clouds' lit rims. */
    val deep: Color,
    /** The walls' other tint, the ribs and a third of the streaks. */
    val body: Color,
    /** The travelling bands' lit edge and the rarest streaks. */
    val accent: Color,
    /** Another third of the streaks; the [body]'s where the side has no line of its own. */
    val line: Color = body,
    /** The one soft light of the calm scene (reduced motion). */
    val calm: Color = deep,
    deepGain: Float = HyperspaceConfig.ACCENT3_GAIN,
    bodyGain: Float = HyperspaceConfig.ACCENT2_GAIN,
    accentGain: Float = HyperspaceConfig.ACCENT_GAIN,
    lineGain: Float = bodyGain,
) {
    internal val deepLight = deep.times(deepGain)
    internal val bodyLight = body.times(bodyGain)
    internal val accentLight = accent.times(accentGain)
    internal val lineLight = line.times(lineGain)

    private fun Color.times(gain: Float) = floatArrayOf(red * gain, green * gain, blue * gain)

    companion object {
        /** The theme's: the main and the second accent lead, the third stays a hint. */
        fun of(colors: DelosColors) = TunnelColours(ground = colors.bg, deep = colors.accent3, body = colors.accent2, accent = colors.accent)
    }
}
