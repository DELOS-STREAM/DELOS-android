package com.limelight.shell.screens

import com.limelight.shell.ui.FocusSpacing
import com.limelight.shell.ui.PILL_HEIGHT
import kotlin.math.floor

/**
 * How the device benchmark's result slide fits its content area (owner, 2026-12-14; prototype `build/bench-fit-proto/a.html`, variant A
 * "range switch"; docs/DESIGN_SYSTEM.md L4–L6). Each [Layout] in turn is built ([build]: its table's columns for the area) and measured as
 * the slide would lay it out, every gap at its floor; the first that fits the slide's area is shown ([choose]). Text never shrinks, so the
 * breakpoints come from the measured slide (they grow with the interface size and the fonts), not from numbers per device. When none fits,
 * the one that reaches least past the area is shown, every block at its size and its gaps at their floors (it may run into the side
 * margins or into the room below the slide). Stage pixels.
 */
internal object BenchmarkResultFit {
    /**
     * The layouts in the order they are tried. [oneRange]: the table shows one range at a time, one line per cell, and an SDR | HDR
     * switch picks it (when the display measured HDR too; otherwise the only range is SDR and there is no switch).
     */
    enum class Layout(val oneRange: Boolean) {
        /** The full table, SDR above HDR in each cell; the heat line under the table, Run again alone below. */
        E1(false),

        /** Side by side on very wide stages: heading, frame rates and Run again on the left, E1's table and the heat line on the right. */
        W(false),

        /** One range at a time, one line per cell, E1's column widths; the switch right of the frame rates, the heat line beside Run again. */
        A1(true),

        /** A1 with narrow columns (the area's width shared, down to the widest cell). */
        A2(true),

        /** A2 with the switch beside Run again and the heat line back under the table (the narrowest). */
        A3(true),
    }

    /** The page dots above the slides and their gap to the slide: the slide's area is the content area less these. */
    const val DOTS = 56f
    const val DOTS_GAP = 22f
    const val SLIDE_TOP = DOTS + DOTS_GAP

    /** Inside the heading: title → note, note → frame rates. */
    const val TITLE_NOTE = 10f
    const val NOTE_TABS = 22f

    /** The note wraps at this width at most (and at the area's width). */
    const val NOTE_MAX = 1000f

    /** Floor of the gap heading → table (the heading's own spacing, L4). */
    const val FLOOR_HEAD = 22f

    /** Floor of the gap table (or heat) → Run again: the pill's focus clearance (L4, `2 × reach + 8`). */
    val FLOOR_FOOT = FocusSpacing.PILL.minGap(PILL_HEIGHT)

    /** Table → heat line under it; heat (or the switch) → Run again in one row. */
    const val HEAT_GAP = 22f
    const val FOOT_GAP = 48f

    /** The thin divider between the frame rates and the switch, with its margins (26 + 1 + 26). */
    const val SWITCH_DIVIDER = 1f
    const val SWITCH_MARGIN = 26f

    /** W: between the two columns, and heading → Run again in the left one. */
    const val SPLIT_GAP = 96f
    const val SPLIT_STACK = 56f

    /** E1's table: size column, result columns and card padding (E1, W, A1). */
    const val WIDE_FIRST = 300f
    const val WIDE_COLUMN = 320f
    const val WIDE_PADDING = 40f

    /** The narrow table (A2, A3): size column and card padding; the result columns share the rest up to [WIDE_COLUMN]. */
    const val NARROW_FIRST = 200f
    const val NARROW_PADDING = 28f

    /** Air a column keeps beside its widest content. */
    const val COLUMN_AIR = 22f

    /**
     * The widest contents of the table's columns, measured: [sizeColumn] (a size or the own tag), [oneCell] (a one-line cell or a tool
     * heading), [bothCell] (an SDR / HDR line of an E1 cell or a tool heading; null with one range).
     */
    data class Cells(val sizeColumn: Float, val oneCell: Float, val bothCell: Float?)

    /** A layout's table for an area: its [first] column, result [column]s and [padding]. */
    data class Fit(val layout: Layout, val first: Float, val column: Float, val padding: Float) {
        val tableWidth: Float get() = 2f * padding + first + 3f * column
    }

    /** A layout as measured with its gaps at their floors: the [width] and [height] it needs. */
    data class Need(val fit: Fit, val width: Float, val height: Float)

    /**
     * [layout]'s table for an area [width] wide, or null when its fixed columns (E1, W, A1) are narrower than their widest cell (a long
     * translation, a large interface size). A2 / A3 always build: columns narrower than their widest cell widen to it, and the slide then
     * no longer fits the width.
     */
    fun build(layout: Layout, cells: Cells, width: Float): Fit? = when (layout) {
        Layout.E1, Layout.W, Layout.A1 -> {
            val cell = if (layout.oneRange) cells.oneCell else cells.bothCell ?: cells.oneCell
            if (cell + COLUMN_AIR > WIDE_COLUMN) null
            else Fit(layout, maxOf(WIDE_FIRST, cells.sizeColumn + COLUMN_AIR), WIDE_COLUMN, WIDE_PADDING)
        }
        Layout.A2, Layout.A3 -> {
            val first = maxOf(NARROW_FIRST, cells.sizeColumn + COLUMN_AIR)
            val shared = floor((width - 2f * NARROW_PADDING - first) / 3f)
            Fit(layout, first, minOf(WIDE_COLUMN, shared).coerceAtLeast(cells.oneCell + COLUMN_AIR), NARROW_PADDING)
        }
    }

    /**
     * The layout for an area [width] × [height] from the measured [needs] (in [Layout]'s order; read lazily, so the rest is not
     * measured once one fits): the first that fits, else the one that reaches least past the area on any edge (half its excess width
     * per side, or its excess height below), the earlier one on a tie.
     */
    fun choose(needs: Sequence<Need>, width: Float, height: Float): Need {
        val tried = mutableListOf<Need>()
        for (need in needs) {
            if (need.width <= width && need.height <= height) return need
            tried += need
        }
        return tried.minBy { maxOf((it.width - width) / 2f, it.height - height) }
    }

    /**
     * The two gaps of a stacked layout (heading → table, table → Run again) in an area [height] high, for a slide that needs [need]
     * with both at their floors: the free height shared equally (as `SpaceBetween`), neither below its floor.
     */
    fun gaps(need: Float, height: Float): Pair<Float, Float> {
        val total = FLOOR_HEAD + FLOOR_FOOT + (height - need).coerceAtLeast(0f)
        val half = total / 2f
        return when {
            half < FLOOR_FOOT -> (total - FLOOR_FOOT) to FLOOR_FOOT
            half < FLOOR_HEAD -> FLOOR_HEAD to (total - FLOOR_HEAD)
            else -> half to half
        }
    }
}
