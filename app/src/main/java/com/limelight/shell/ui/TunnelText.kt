package com.limelight.shell.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow

/**
 * Where the launch tunnel steps back behind the information: the block's middle and half its size, in heights of the screen from the
 * screen's middle. The tunnel makes room, never the text: what is dim there stays, what is bright nears a [ceiling] that leaves the dimmest
 * line [CONTRAST] : 1, and a particle keeps [DUST] of its light. The numbers are measured (`TunnelTextInstrumentation`).
 */
@Immutable
internal data class TunnelText(val x: Float, val y: Float, val halfWidth: Float, val halfHeight: Float) {
    /** [share] of the way to [target]. */
    fun towards(target: TunnelText, share: Float) = TunnelText(x + (target.x - x) * share, y + (target.y - y) * share,
        halfWidth + (target.halfWidth - halfWidth) * share, halfHeight + (target.halfHeight - halfHeight) * share)

    companion object {
        const val CONTRAST = 4.5f
        const val DUST = .025f

        /** What the scene leaves for particles that lie over each other, a share of white as the screen's values count it. */
        private const val DUST_ROOM = .055f
        private const val PADDING = .015f

        /** The lines change: the place is at least this wide to each side. */
        private const val HALF_WIDTH = .46f

        /** The time in which the place follows a block that grows or shrinks, in seconds. */
        private const val FOLLOWS = .15f

        /** Until the block is measured: a title, the lines, the bar and the percentage on a 1920 × 1080 stage. */
        val Usual = TunnelText(0f, .312f, HALF_WIDTH, .11f)

        /** The place of the information at [block] in a scene of [width] × [height]. */
        fun of(block: Rect, width: Float, height: Float): TunnelText {
            if (height <= 0f || block.height <= 0f) return Usual
            return TunnelText((block.center.x - width / 2f) / height, block.center.y / height - .5f,
                max(HALF_WIDTH, block.width / height / 2f + PADDING), block.height / height / 2f + PADDING)
        }

        /** How much of the way to a new place one frame of [dt] seconds goes. */
        fun follow(dt: Float) = 1f - exp(-dt.coerceIn(0f, HyperspaceTravel.MAX_STEP) / FOLLOWS)

        /** The brightest (luminance) the scene may be behind the information whose dimmest line is [ink]. */
        fun ceiling(ink: Color): Float {
            val whole = max((ink.luminance() + .05f) / CONTRAST - .05f, 0f)
            return max(whole.pow(1f / 2.2f) - DUST_ROOM, .05f).pow(2.2f)
        }
    }
}
