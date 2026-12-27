package com.limelight.shell.xbox

import com.limelight.shell.ui.FocusLook
import com.limelight.shell.ui.FocusSpacing

/**
 * The Game Pass card's arithmetic (docs/DESIGN_SYSTEM.md, "Game Pass card"), stage pixels: what stands in a card [Room.width] wide beside its
 * picture, from the texts as measured. Text keeps its size and is never cut; what gives way, in this order: the bar's length, the first
 * cover's width, the call to action's own column (it moves to the name's line), the bar, the covers one by one, the hours, the number of games.
 */
internal object GamePassCardFit {
    const val RADIUS = 34f

    /** The widest card, and the widest one with a single line of name and plan ([LOW]). */
    const val WIDTH = 1480f
    const val WIDTH_LOW = 1560f

    /** The card's heights: the prototype's, the least one with two lines of name and plan, and the phone's with one. */
    const val HEIGHT = 176f
    const val HEIGHT_SMALL = 160f
    const val LOW = 104f

    /** Between the card's edge and its parts on all four sides, and between the parts. */
    const val PAD = FocusSpacing.AIR
    const val PAD_LOW = 16f
    const val GAP = 24f
    const val COVER_GAP = 12f
    const val COVER_RADIUS = 16f

    /** Name and plan in one line ([LOW]). */
    const val NAME_GAP = 18f

    /** Inside a reading: from its glyph to its text, and to the hours' bar. */
    const val READING_GAP = 10f
    const val BAR_GAP = 16f
    const val BAR = 120f
    const val BAR_SHORT = 72f

    /** The focused card grows by 1 % ([FocusSpacing.TILE]'s 5.5 would be 81 px of width); its ring is 4 wide, 2 outside, the light reaches to 11. */
    const val FOCUS_SCALE = 1.01f
    const val PRESS_SCALE = .985f
    const val RING = 4f
    const val RING_GAP = 2f
    val LOOK = FocusLook(FOCUS_SCALE, outset = 7f, band = 4f)

    fun pad(height: Float) = if (height <= LOW) PAD_LOW else PAD

    /** The widths of the texts: the [name], the [plan], the call to action [go] with its chevron, the readings with their glyphs. */
    data class Texts(val name: Float, val plan: Float, val go: Float, val score: Float, val games: Float, val gamesShort: Float, val hours: Float)

    data class Room(val width: Float, val height: Float) {
        val pad get() = pad(height)
        val inner get() = height - 2f * pad
        val oneLine get() = height <= LOW
    }

    /**
     * Where the call to action stands: in a column of its own; centred at the end of the texts, where only the name and the plan keep clear of
     * it and the readings pass under it; or on the name's line.
     */
    enum class Go { BESIDE, OVER, LINE }

    /** The least inner height in which the readings pass under a centred call to action. */
    const val OVER_LEAST = 120f

    /** [wide]: the first cover is 16:9. [bar]: 0 without one. */
    data class Fit(val go: Go, val covers: Int, val wide: Boolean, val bar: Float, val shortGames: Boolean, val games: Boolean = true, val hours: Boolean = true)

    fun cover(inner: Float, wide: Boolean): Float = if (wide) inner * 16f / 9f else inner * 2f / 3f

    /** What the parts of [fit] need between the card's paddings. */
    fun width(fit: Fit, texts: Texts, room: Room): Float {
        val id = if (texts.plan == 0f) texts.name else if (room.oneLine) texts.name + NAME_GAP + texts.plan else maxOf(texts.name, texts.plan)
        val readings = listOf(
            texts.score, if (!fit.games) 0f else if (fit.shortGames) texts.gamesShort else texts.games,
            if (!fit.hours || texts.hours == 0f) 0f else texts.hours + if (fit.bar > 0f) BAR_GAP + fit.bar else 0f,
        ).filter { it > 0f }
        val line = readings.sum() + GAP * (readings.size - 1).coerceAtLeast(0)
        val nameLine = when (fit.go) {
            Go.BESIDE -> id
            Go.OVER -> id + GAP + texts.go
            Go.LINE -> (if (room.oneLine) id else texts.name) + GAP + texts.go
        }
        val covers = if (fit.covers == 0) 0f else cover(room.inner, fit.wide) + (fit.covers - 1) * (cover(room.inner, false) + COVER_GAP) + GAP + if (fit.go != Go.LINE) COVER_GAP else 0f
        return room.inner + GAP + maxOf(nameLine, id, line) + (if (fit.go == Go.BESIDE) GAP + texts.go else 0f) + covers
    }

    /** The richest card for [count] covers that fits beside [taken] px that are not free; the last one where none does (its name then ends in an ellipsis). */
    fun choose(texts: Texts, room: Room, count: Int, taken: Float = 0f): Fit {
        val some = count > 0
        val over = if (room.inner >= OVER_LEAST) Go.OVER else Go.BESIDE
        val options = listOf(
            Fit(Go.BESIDE, count, some, BAR, shortGames = false), Fit(over, count, some, BAR, false), Fit(over, count, some, BAR_SHORT, false),
            Fit(over, count, false, BAR, false), Fit(Go.LINE, count, false, BAR_SHORT, true), Fit(Go.LINE, count, false, 0f, true),
        ) + (count - 1 downTo 0).map { Fit(Go.LINE, it, false, 0f, true) } +
            Fit(Go.LINE, 0, false, 0f, true, hours = false) + Fit(Go.LINE, 0, false, 0f, true, games = false, hours = false)
        return options.firstOrNull { width(it, texts, room) <= room.width - 2f * room.pad - taken } ?: options.last()
    }
}
