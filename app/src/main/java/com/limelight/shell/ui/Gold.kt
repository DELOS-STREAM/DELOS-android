package com.limelight.shell.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle

/**
 * The gold of the PlayStation side ([DelosColors.gold]; owner, 2026-12-29, prototype `ps-zlata-1`, variant C): blue is what you control,
 * gold shows a value and decorates. Its lines and dots are [DelosColors.accent3], its text and icons [DelosColors.accent3Text]. A side
 * without it draws everything as before.
 *
 * Gold never lies on the edge of glass: a surface drawn with [glass], and one whose live glass the light look replaces, keeps its own light
 * edge in both looks; there only the content is gold (docs/DESIGN_SYSTEM.md, "PlayStation gold").
 */
@Immutable
data class Gold(
    /** The blue a value's line passes before it turns gold ([valueBrush]). */
    val middle: Color,
    /** Gold on a blue fill: the line under a chosen tab, the ring of a switch that is on. It never carries a meaning alone. */
    val onFill: Color,
)

/** The line of a value (a slider, a progress bar): from [from] to [far], or on a side with gold through a light blue to its gold end. */
fun DelosColors.valueBrush(from: Color = fill, far: Color = progress, startX: Float = 0f, endX: Float = Float.POSITIVE_INFINITY): Brush =
    gold?.let { Brush.horizontalGradient(0f to accent, .60f to it.middle, .94f to accent3, startX = startX, endX = endX) }
        ?: Brush.horizontalGradient(listOf(from, far), startX = startX, endX = endX)

/** The colour of an icon or a number that only shows something: gold on a side that has it, else [other]. */
fun DelosColors.shownIn(other: Color): Color = if (gold != null) accent3Text else other

/** The halo of a slider's held knob: blue where [accent3] is gold, for the knob is what you control. */
val DelosColors.knobHalo: Color get() = if (gold != null) accent else accent3

/** A slider's knob; [ringed] on a side with gold in a gold ring around its light middle. */
fun DrawScope.drawKnob(colors: DelosColors, radius: Float, center: Offset, ringed: Boolean = true) {
    if (!ringed || colors.gold == null) return drawCircle(colors.text, radius, center)
    drawCircle(colors.accent3, radius, center)
    drawCircle(if (colors.dark) colors.text else Color.White, radius * GOLD_KNOB_MIDDLE, center)
}

/** A short gold line with round ends, [size] from [topLeft]. */
fun DrawScope.drawGoldLine(color: Color, topLeft: Offset, size: Size) = drawRoundRect(color, topLeft, size, CornerRadius(size.height / 2f))

/**
 * A small text that stands on the moving background, where the PlayStation side's gold line passes under it: with an edge of the ground's
 * colour round its letters, in both themes and on a TV, whose still line may lie there for good. On a side without gold the text alone.
 */
@Composable
fun GroundedText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    val colors = LocalDelosColors.current
    if (colors.gold == null) return BasicText(text, modifier, style = style)
    Box(modifier) {
        BasicText(text, Modifier.clearAndSetSemantics { },
            style = style.copy(color = colors.bg.copy(alpha = GROUND_EDGE), drawStyle = Stroke(7f * stageUnit(), join = StrokeJoin.Round)))
        BasicText(text, style = style)
    }
}

private const val GROUND_EDGE = .7f

/** The short gold line under a name, a chosen tab and a typed digit, stage pixels. */
const val GOLD_LINE_WIDTH = 34f
const val GOLD_LINE_HEIGHT = 4f

private const val GOLD_KNOB_MIDDLE = .81f
