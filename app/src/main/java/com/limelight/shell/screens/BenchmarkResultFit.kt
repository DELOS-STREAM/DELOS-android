package com.limelight.shell.screens

import com.limelight.shell.ui.FocusSpacing
import com.limelight.shell.ui.PILL_HEIGHT
import kotlin.math.floor

/**
 * How the device benchmark's result slide fits its content area (owner, 2026-12-14; prototype `build/bench-fit-proto/a.html`, variant A
 * "range switch"; docs/DESIGN_SYSTEM.md L4–L6). The first layout of [Layout] whose measured blocks fit the slide's area with every gap at
 * or above its floor is shown; text never shrinks, so the breakpoints come from the measured blocks (they grow with the interface size),
 * not from numbers per device. When none fits, the last one (A3, the narrowest) is shown with its gaps at their floors. Stage pixels.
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

    /** E1's table: size column, result columns and card padding (E1, A1). */
    const val WIDE_FIRST = 300f
    const val WIDE_COLUMN = 320f
    const val WIDE_PADDING = 40f

    /** The narrow table (A2, A3): size column and card padding; the result columns share the rest up to [WIDE_COLUMN]. */
    const val NARROW_FIRST = 200f
    const val NARROW_PADDING = 28f

    /** Air a column keeps beside its widest content. */
    const val COLUMN_AIR = 22f

    data class Size(val width: Float, val height: Float)

    /**
     * The measured blocks: [title], [note] (wrapped at its width), [tabs] (the frame-rate row with its L2 / R2 badges), [rangeSwitch]
     * (null with one range), [bothTable] the E1 table's height (null with one range), [oneTable] the one-line table's height, [heat],
     * [pill] (Run again), and the widest contents: [sizeColumn] (a size or the own tag), [oneCell] (a one-line cell or a tool heading),
     * [bothCell] (an SDR / HDR line of an E1 cell or a tool heading).
     */
    data class Blocks(
        val title: Size, val note: Size, val tabs: Size, val rangeSwitch: Size?, val bothTable: Float?, val oneTable: Float,
        val heat: Size, val pill: Size, val sizeColumn: Float, val oneCell: Float, val bothCell: Float,
    )

    /** A layout as built for an area: its table's [first] column, result [column]s and [padding], and the [width] and [height] it needs. */
    data class Fit(val layout: Layout, val first: Float, val column: Float, val padding: Float, val width: Float, val height: Float) {
        val tableWidth: Float get() = 2f * padding + first + 3f * column
    }

    /** The layout for an area [width] × [height]: the first that fits with every floor, else A3 as built. */
    fun pick(blocks: Blocks, width: Float, height: Float): Fit {
        val all = Layout.entries.mapNotNull { build(it, blocks, width) }
        return all.firstOrNull { it.width <= width && it.height <= height } ?: all.last()
    }

    /**
     * [layout] built for an area [width] wide, or null when its fixed columns (E1, W, A1) are narrower than their widest cell (a long
     * translation, a large interface size). A2 / A3 always build: columns narrower than their widest cell widen to it, and the table then
     * no longer fits the width. With one range (no HDR) the A layouts have no switch: one line per cell, A3 the heat line under the table.
     */
    fun build(layout: Layout, blocks: Blocks, width: Float): Fit? {
        val head = headHeight(blocks)
        val switch = blocks.rangeSwitch
        return when (layout) {
            Layout.E1, Layout.W -> {
                val cell = if (switch != null) blocks.bothCell else blocks.oneCell
                if (cell + COLUMN_AIR > WIDE_COLUMN) return null
                val first = maxOf(WIDE_FIRST, blocks.sizeColumn + COLUMN_AIR)
                val table = blocks.bothTable ?: blocks.oneTable
                val fit = Fit(layout, first, WIDE_COLUMN, WIDE_PADDING, 0f, 0f)
                if (layout == Layout.E1) fit.copy(
                    width = maxOf(headWidth(blocks, inline = false, width), fit.tableWidth, blocks.heat.width, blocks.pill.width),
                    height = head + FLOOR_HEAD + table + HEAT_GAP + blocks.heat.height + FLOOR_FOOT + blocks.pill.height,
                ) else fit.copy(
                    width = maxOf(headWidth(blocks, inline = false, width), blocks.pill.width) + SPLIT_GAP + maxOf(fit.tableWidth, blocks.heat.width),
                    height = maxOf(head + SPLIT_STACK + blocks.pill.height, table + HEAT_GAP + blocks.heat.height),
                )
            }
            Layout.A1 -> {
                if (blocks.oneCell + COLUMN_AIR > WIDE_COLUMN) return null
                val fit = Fit(layout, maxOf(WIDE_FIRST, blocks.sizeColumn + COLUMN_AIR), WIDE_COLUMN, WIDE_PADDING, 0f, 0f)
                fit.copy(width = maxOf(headWidth(blocks, inline = true, width), fit.tableWidth, footWidth(blocks)),
                    height = headHeight(blocks, inline = true) + FLOOR_HEAD + blocks.oneTable + FLOOR_FOOT + maxOf(blocks.heat.height, blocks.pill.height))
            }
            Layout.A2, Layout.A3 -> {
                val first = maxOf(NARROW_FIRST, blocks.sizeColumn + COLUMN_AIR)
                val least = blocks.oneCell + COLUMN_AIR
                val shared = floor((width - 2f * NARROW_PADDING - first) / 3f)
                val fit = Fit(layout, first, minOf(WIDE_COLUMN, shared).coerceAtLeast(least), NARROW_PADDING, 0f, 0f)
                if (layout == Layout.A2) fit.copy(width = maxOf(headWidth(blocks, inline = true, width), fit.tableWidth, footWidth(blocks)),
                    height = headHeight(blocks, inline = true) + FLOOR_HEAD + blocks.oneTable + FLOOR_FOOT + maxOf(blocks.heat.height, blocks.pill.height))
                else fit.copy(
                    width = maxOf(headWidth(blocks, inline = false, width), fit.tableWidth, blocks.heat.width,
                        (switch?.let { it.width + FOOT_GAP } ?: 0f) + blocks.pill.width),
                    height = head + FLOOR_HEAD + blocks.oneTable + HEAT_GAP + blocks.heat.height + FLOOR_FOOT +
                        maxOf(switch?.height ?: 0f, blocks.pill.height),
                )
            }
        }
    }

    /**
     * The two gaps of a stacked layout (heading → table, table → Run again) in an area [height] high: the free height shared equally
     * (as `SpaceBetween`), neither below its floor. A layout that does not fit gets both floors.
     */
    fun gaps(fit: Fit, height: Float): Pair<Float, Float> {
        val total = FLOOR_HEAD + FLOOR_FOOT + (height - fit.height).coerceAtLeast(0f)
        val half = total / 2f
        return when {
            half < FLOOR_FOOT -> (total - FLOOR_FOOT) to FLOOR_FOOT
            half < FLOOR_HEAD -> FLOOR_HEAD to (total - FLOOR_HEAD)
            else -> half to half
        }
    }

    private fun headHeight(blocks: Blocks, inline: Boolean = false): Float = blocks.title.height + TITLE_NOTE + blocks.note.height + NOTE_TABS +
        maxOf(blocks.tabs.height, if (inline) blocks.rangeSwitch?.height ?: 0f else 0f)

    private fun headWidth(blocks: Blocks, inline: Boolean, width: Float): Float {
        val switch = blocks.rangeSwitch?.takeIf { inline }
        val row = blocks.tabs.width + (switch?.let { 2f * SWITCH_MARGIN + SWITCH_DIVIDER + it.width } ?: 0f)
        // The note wraps to the area, so it never makes the heading wider than the area
        return maxOf(blocks.title.width, minOf(blocks.note.width, width), row)
    }

    private fun footWidth(blocks: Blocks): Float = blocks.heat.width + FOOT_GAP + blocks.pill.width
}
