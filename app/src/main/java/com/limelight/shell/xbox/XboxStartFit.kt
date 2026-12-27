package com.limelight.shell.xbox

import com.limelight.shell.ui.CircleRowLayout
import com.limelight.shell.ui.FocusSpacing
import com.limelight.shell.ui.PILL_HEIGHT
import com.limelight.shell.ui.RoomShare
import kotlin.math.ceil

/**
 * How the XBOX side of the start screen fits its content area with the Game Pass card in it (owner, 2026-12-27, prototype `xbox-proto`;
 * docs/DESIGN_SYSTEM.md, "Layout variant chain"): the heading, the consoles, the card, and the settings pill with the notice beside it.
 * The column breathes ("Breathing row and column"): the gaps beside the focused part open to its reach and the focus air, the others
 * rest. Where it does not fit, the circles get smaller, then the card, then the labels stand beside the circles and the card takes one
 * line for name and plan (L6, L12), then the line under the greeting goes; text keeps its size (L5) and only the last resort scrolls. Pure; stage pixels. `XboxStartFitTest`.
 */
internal object XboxStartFit {
    /** Under the heading at rest. */
    const val FLOOR = 32f

    /** The most one of the three gaps takes of the room that is left over, and that on a tablet. */
    const val SHARE = 16f
    const val SHARE_TABLET = 40f

    /** A circle's item and the gap between two; the narrower item where the row would scroll with the full one. */
    const val ITEM = CircleRowLayout.ITEM_WIDTH
    const val ITEM_SMALL = 196f
    const val ITEM_GAP = 32f

    /** The gap of a row with the labels beside the circles where the full one would make it scroll: a focused circle's reach and the focus air. */
    const val BESIDE_GAP_LEAST = 44f

    const val CIRCLE = CircleRowLayout.CIRCLE
    const val CIRCLE_SMALL = 144f
    /** Beside their labels: the phone's circle, between the start screen's small one and its least. */
    const val CIRCLE_LOW = 112f
    const val CIRCLE_LEAST = 96f
    /** Under labels in a narrow row ([NARROW]). */
    const val CIRCLE_NARROW = 128f

    /** The notice stands this far from the pill, on at most this width. */
    const val NOTICE_GAP = 48f
    const val NOTICE_WIDTH = 1000f
    const val NOTICE_LEAST = 280f

    val PILL_REACH = FocusSpacing.PILL.reach(PILL_HEIGHT)

    /** The part of the column that has the focus. */
    enum class Part { ROW, CARD, PILL }

    /** The measured parts: the [heading], it without its second line ([greeting]), the tallest texts of a circle under it ([below]) and [beside] it, the pill's line with the notice ([line]); [texts]: the widths of the texts beside each circle. */
    data class Parts(val heading: Float, val greeting: Float, val below: Float, val beside: Float, val line: Float, val texts: List<Float> = emptyList())

    /** [area]: the content area's height; [width]: the content's; [row]: what a row with labels beside the circles has; [tablet]: it has clearly more room than the Odin's ([RoomShare.tablet]). */
    data class Room(val area: Float, val width: Float, val tablet: Boolean = false, val row: Float = width)

    data class Fit(
        val beside: Boolean, val circle: Float, val item: Float, val card: GamePassCardFit.Room, val scroll: Boolean,
        /** The three gaps (under the heading, the circles, the card) while each [Part] has the focus. */
        val gaps: Map<Part, List<Float>>,
        /** Where the column starts under the content area's top. */
        val top: Float,
        /** The line under the greeting shows. */
        val sub: Boolean = true,
    )

    private class Step(val beside: Boolean, val circle: Float, val card: Float, val sub: Boolean = true)

    // Smaller before another layout (L12): the circle goes down pixel by pixel, so a stage a little lower than the Odin's looks the same
    private val STEPS = (CIRCLE.toInt() downTo CIRCLE_SMALL.toInt()).map { Step(false, it.toFloat(), GamePassCardFit.HEIGHT) } + listOf(
        Step(false, CIRCLE_SMALL, GamePassCardFit.HEIGHT_SMALL),
        Step(true, CIRCLE_SMALL, GamePassCardFit.HEIGHT_SMALL), Step(true, CIRCLE_LOW, GamePassCardFit.HEIGHT_SMALL),
        Step(true, CIRCLE_LOW, GamePassCardFit.LOW), Step(true, CIRCLE_LEAST, GamePassCardFit.LOW),
        Step(true, CIRCLE_LEAST, GamePassCardFit.LOW, sub = false),
    )
    // A row that would scroll with its labels beside the circles, but shows every console whole with them under smaller ones
    private val NARROW = listOf(GamePassCardFit.HEIGHT_SMALL, GamePassCardFit.LOW).flatMap { card -> listOf(CIRCLE_NARROW, CIRCLE_LOW).map { Step(false, it, card) } }
    private val TABLET = Step(false, CircleRowLayout.BIG_CIRCLE, GamePassCardFit.HEIGHT)

    /** The gaps while each part has the focus, and what the pill reaches past the column's end. */
    private fun needs(step: Step): Map<Part, List<Float>> {
        val row = ceil(CircleRowLayout.LOOK.reach(step.circle) + FocusSpacing.AIR)
        val card = ceil(GamePassCardFit.LOOK.reach(step.card) + FocusSpacing.AIR)
        val pill = ceil(PILL_REACH + FocusSpacing.AIR)
        val rest = FocusSpacing.AIR
        // Under a circle stands its label, which slides away from the ring itself: only labels beside the circles leave the ring to the card
        return mapOf(Part.ROW to listOf(maxOf(FLOOR, row), if (step.beside) row else rest, rest), Part.CARD to listOf(FLOOR, card, card), Part.PILL to listOf(FLOOR, rest, pill))
    }

    private fun row(step: Step, parts: Parts): Float =
        if (step.beside) maxOf(step.circle, parts.beside) else step.circle + CircleRowLayout.labelGap(step.circle) + parts.below

    /** The column's height in [step] with its gaps at their widest. */
    private fun height(step: Step, parts: Parts): Float =
        (if (step.sub) parts.heading else parts.greeting) + row(step, parts) + step.card + line(parts.line) + needs(step).values.maxOf { it.sum() }

    /** The pill stands in the middle of the notice's lines; its focus reach stays in the area. */
    private fun line(notice: Float) = maxOf(notice, PILL_HEIGHT).let { it + maxOf(0f, PILL_REACH - (it - PILL_HEIGHT) / 2f) }

    /** The item's width of [count] circles [circle] across in a row [width] wide. */
    fun item(count: Int, circle: Float, width: Float): Float {
        val full = ITEM + maxOf(0f, circle - CIRCLE)
        return if (count * full + (count - 1) * ITEM_GAP <= width) full else maxOf(ITEM_SMALL, circle + ITEM_SMALL - CIRCLE)
    }

    private fun besideWidth(texts: List<Float>, circle: Float): Float = texts.sumOf { (circle + CircleRowLayout.labelGap(circle) + it).toDouble() }.toFloat()

    private fun besideFits(texts: List<Float>, circle: Float, width: Float): Boolean = besideWidth(texts, circle) + (texts.size - 1) * BESIDE_GAP_LEAST <= width

    /** The gap between circles [circle] across with their labels, [texts] wide, beside them in a row [width] wide; the full one where even the least one scrolls. */
    fun besideGap(texts: List<Float>, circle: Float, width: Float): Float {
        val items = besideWidth(texts, circle)
        val most = CircleRowLayout.GAP.gap
        val gap = if (texts.size < 2) most else minOf(most, (width - items) / (texts.size - 1))
        return if (gap < BESIDE_GAP_LEAST) most else gap
    }

    fun choose(parts: Parts, room: Room, count: Int): Fit {
        val steps = if (room.tablet) listOf(TABLET) + STEPS else STEPS
        fun fits(step: Step) = height(step, parts) <= room.area + .5f
        val first = steps.firstOrNull(::fits)
        // Only where the consoles fit under their labels and not with them beside
        val narrow = first == null || first.beside
        val whole = narrow && count * ITEM_SMALL + (count - 1) * ITEM_GAP <= room.width && !besideFits(parts.texts, (first ?: STEPS.last()).circle, room.row)
        val step = (if (whole) NARROW.firstOrNull(::fits) else null) ?: first
        val shown = step ?: STEPS.last()
        val left = maxOf(0f, room.area - height(shown, parts))
        val share = (left / 3f).coerceAtMost(if (room.tablet) SHARE_TABLET else SHARE)
        val card = GamePassCardFit.Room(minOf(room.width, if (shown.card <= GamePassCardFit.LOW) GamePassCardFit.WIDTH_LOW else GamePassCardFit.WIDTH), shown.card)
        return Fit(shown.beside, shown.circle, item(count, shown.circle, room.width), card, scroll = step == null,
            needs(shown).mapValues { (_, gaps) -> gaps.map { it + share } }, top = (left - 3f * share) / 2f, sub = shown.sub)
    }

    /** The notice's width beside a pill [pill] wide in a card's width [width]. */
    fun noticeWidth(width: Float, pill: Float): Float = (width - pill - NOTICE_GAP - PILL_REACH).coerceIn(NOTICE_LEAST, NOTICE_WIDTH)
}

/**
 * The two cards of a side with no account yet: [Look.TALL] with the glyph over the texts, [Look.LOW] with it before them; side by side while
 * each keeps [LEAST], else under each other.
 */
internal object XboxEntryFit {
    enum class Look { TALL, LOW }

    const val TALL_WIDTH = 560f
    const val LOW_WIDTH = 740f
    const val LEAST = 460f
    const val GAP = 64f
    const val GAP_LEAST = 44f
    /** Under each other on a low stage: still the focused card's reach and the focus air. */
    const val GAP_TIGHT = 36f
    const val PAD_TIGHT = 16f
    const val DISC = 104f
    const val DISC_LOW = 80f
    const val RADIUS = 34f

    /** [tight]: the cards' padding and the gap between them at their least. */
    data class Fit(val look: Look, val width: Float, val gap: Float, val stacked: Boolean, val tight: Boolean = false)

    /** The layouts to try for [count] cards in a content [width] wide, the best one first; the low ones once more, tight, before the page would scroll. */
    fun options(count: Int, width: Float): List<Fit> {
        fun beside(look: Look, most: Float): Fit? {
            val gap = if (count * most + (count - 1) * GAP <= width) GAP else GAP_LEAST
            val each = minOf(most, (width - (count - 1) * gap) / count)
            return Fit(look, each, gap, stacked = false).takeIf { each >= LEAST || count == 1 }
        }
        val roomy = listOfNotNull(beside(Look.TALL, TALL_WIDTH), beside(Look.LOW, LOW_WIDTH), Fit(Look.LOW, minOf(width, LOW_WIDTH), GAP_LEAST, stacked = true))
        return roomy + roomy.filter { it.look == Look.LOW }.map { it.copy(tight = true, gap = if (it.stacked) GAP_TIGHT else it.gap) }
    }
}
