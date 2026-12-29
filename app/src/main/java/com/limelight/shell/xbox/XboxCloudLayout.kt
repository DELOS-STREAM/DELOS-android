package com.limelight.shell.xbox

import com.limelight.shell.ui.Compact
import com.limelight.shell.ui.FIELD_HEIGHT
import com.limelight.shell.ui.FIELD_LOOK
import com.limelight.shell.ui.FocusLook
import com.limelight.shell.ui.FocusSpacing
import com.limelight.shell.ui.ScreenFooter
import com.limelight.shell.ui.ScreenHeader
import com.limelight.shell.ui.StageMetrics
import com.limelight.shell.ui.StageShape
import com.limelight.shell.ui.StatusBarLayout
import com.limelight.shell.ui.contentArea
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Where everything of the cloud's page stands on a stage, in stage px (owner, 2026-12-28; prototype C): the player's strip, the box with the
 * games played last, the tabs and the grid of 2:3 covers. The strip and the box scroll away with the covers; the tabs stop at the content
 * area's top. [columns]: the player's own number of covers a row, null the stage's.
 * [searching]: the results stand under the search field in one place, and over a [keyboard] that high, which holds the field itself, in the field's place.
 */
internal class XboxCloudLayout(stage: StageMetrics, val hasRecent: Boolean, columns: Int? = null, private val searching: Boolean = false, private val keyboard: Float = 0f) {
    /** The app's compact layout; [narrow] is about square (the lower screen of a two-screen handheld), [flat] a phone. */
    val compact = stage.shape == StageShape.COMPACT
    val narrow = stage.stageWidth < Compact.NARROW_STAGE

    /** Held upright (a tablet): what stands beside another thing has too little room. */
    val upright = stage.stageHeight > stage.stageWidth
    val flat = !narrow && stage.stageHeight < FLAT_HEIGHT
    private val tight = compact || flat

    val left = StatusBarLayout.edge(stage.safe.left)
    val width = stage.stageWidth - left - StatusBarLayout.edge(stage.safe.right)
    private val area = stage.contentArea(ScreenHeader.STATUS_BAR, ScreenFooter.HINT_BAR)
    val top = area.top

    /** Where the covers and their focus end: the content area's limit, over a [keyboard] the focus air above it. */
    val bottom = minOf(stage.stageHeight - area.bottom, if (keyboard > 0f) stage.stageHeight - keyboard - FocusSpacing.AIR else Float.MAX_VALUE)

    /** The search field's top: its ring starts at the content area's. */
    val fieldY = top + FIELD_LOOK.reach(FIELD_HEIGHT)

    /** What the covers start under once the page is scrolled, and how far from it, their focus' own reach not counted. */
    private val pinned = if (!searching) top + TABS_HEIGHT else if (keyboard > 0f) top else fieldY + FIELD_HEIGHT
    private val air = if (searching && keyboard > 0f) 0f else FocusSpacing.AIR

    /** The room from [pinned] to a cover this high: neither its focus nor the one above it comes nearer than the focus air. */
    private fun under(cover: Float) = ceil(air + max(COVER.reach(cover), if (searching && keyboard == 0f) FIELD_LOOK.reach(FIELD_HEIGHT) else 0f))

    /** The tallest cover that stands between [pinned] and [bottom] with its focus. */
    private val tallest = max(LEAST_COVER, floor((bottom - pinned - air - 1f - 2 * COVER.reach(0f)) / COVER.scale))
    private val widest = tallest / COVER_RATIO

    /** The numbers of covers a row this stage can show: none too small to read, none taller than what lies between the tabs and the hints. */
    val choices: IntRange = COLUMNS.filter { n -> fitted(n).let { it >= SMALLEST && widest >= .74f * it } }
        .let { if (it.isEmpty()) COLUMNS.last..COLUMNS.last else it.first()..it.last() }
    private val found = min(330f, tallest) / COVER_RATIO
    val columns = if (searching) max(3, floor((width + 36f) / (found + 36f)).toInt()) else (columns ?: if (narrow) 4 else if (compact && !flat) 5 else 6).coerceIn(choices)

    val coverWidth = floor(min(fitted(this.columns), if (searching) found else widest))
    val coverHeight = (coverWidth * COVER_RATIO).roundToInt().toFloat()
    val gapX = ((width - this.columns * coverWidth) / (this.columns - 1)).let { if (searching) min(it, 46f) else it }
    val gapY = ceil(COVER.minGap(coverHeight))
    val pitch = coverHeight + gapY

    /** The covers' fades under the standing tabs and over the hints, where they are gone. Where only one row fits both give way, so its focus stays clear. */
    private val fades = min(FADE_TOP + FADE_END, max(0f, bottom - pinned - air - 1f - coverHeight - 2 * COVER.reach(coverHeight)))
    val fadeTop = fades * FADE_TOP / (FADE_TOP + FADE_END)
    val fadeEnd = fades - fadeTop

    /** Between the page's blocks: the focus of the bar's tools keeps the air from what stands over them. */
    val gap = ceil(FocusSpacing.AIR + TOOL.reach(TABS_HEIGHT))

    val boxTitleHeight = if (tight) 34f else 38f
    val boxTitleY = FocusSpacing.AIR

    /** The box's cards, all measures from their focus and the focus air: [shown] of them, so that half a card always looks out at the row's end. */
    private inner class Cards(shown: Float) {
        var width = 0f
        var gap = 0f
        var pad = 0f
        init {
            repeat(4) {
                gap = ceil(CARD.minGap(width))
                pad = ceil(FocusSpacing.AIR + CARD.reach(width))
                width = (this@XboxCloudLayout.width - pad - floor(shown) * gap) / shown
            }
        }
        val height = (width * 9f / 16f).roundToInt().toFloat()
        val y = ceil(boxTitleY + boxTitleHeight + FocusSpacing.AIR + CARD.reach(height))
        val box = if (hasRecent) y + height + ceil(CARD.reach(height) + FocusSpacing.AIR) else 0f
    }

    /** How the head gives way on a stage too short for it: smaller cards first, then no strip; a part of the first covers always shows. */
    private val head: Pair<Cards, Float> = run {
        val shown = if (narrow) 2.5f else if (flat) 5.5f else if (compact) 3.5f else 4.5f
        val strip = if (flat || narrow) 100f else 112f
        listOf(shown to strip, shown + 1f to strip, shown + 1f to 0f).map { (n, strip) -> Cards(n) to strip }.run {
            firstOrNull { (cards, strip) ->
                top + (if (strip > 0f) strip + gap else 0f) + (if (hasRecent) cards.box + gap else 0f) + TABS_HEIGHT + under(coverHeight) + LEAST_COVERS <= bottom
            } ?: last()
        }
    }
    /** 0: there is no strip. */
    val stripHeight = head.second
    val cardWidth = head.first.width
    val cardHeight = head.first.height
    val cardGap = head.first.gap
    val cardY = head.first.y
    val boxPad = head.first.pad
    val boxY = if (stripHeight > 0f) stripHeight + gap else 0f
    val boxHeight = head.first.box

    /** The tabs' top while nothing is scrolled; scrolled they stand at [top]. */
    val tabsY = top + (if (hasRecent) boxY + boxHeight else stripHeight) + gap
    /** The first row's top while nothing is scrolled, and the line under the tabs that stand at [top]. */
    val pinnedY = pinned + under(coverHeight)
    val gridY = if (searching) pinnedY else tabsY + TABS_HEIGHT + under(coverHeight)

    /** How far the page scrolls until the tabs stand still. */
    val fold get() = if (gridY > pinnedY && !searching) gridY - pinnedY else 0f

    /** The cover's width for [n] a row, with the room two of them need between them. */
    private fun fitted(n: Int): Float {
        var cover = 0f
        repeat(4) { cover = (width - (n - 1) * ceil(COVER.minGap(cover))) / n }
        return cover
    }

    fun rows(count: Int): Int = (count + columns - 1) / columns

    /** The furthest the page of [count] games scrolls: the last row stands whole above the hints, its focus included. */
    fun end(count: Int): Float = max(0f, gridY + rows(count) * pitch - gapY + COVER.reach(coverHeight) - bottom)

    /**
     * Where the page rests with the focus in [row], coming from [y] of a grid with [count] games: the shortest way to a place where the row
     * and its focus clear both fades, halfway between them where there is only room for one. The first row goes back to the page's
     * top only where it fits there; below it the tabs always stand at the top, so the page never rests half folded.
     */
    fun rest(row: Int, y: Float, count: Int): Float {
        val ring = COVER.reach(coverHeight)
        if (row == 0 && gridY + coverHeight + ring <= bottom) return 0f
        val top0 = gridY + row * pitch
        val high = pinnedY + fadeTop
        val low = bottom - fadeEnd - ring - coverHeight
        val to = if (low - high < pitch * .75f) top0 - ((high + low) / 2).coerceIn(pinnedY, max(pinnedY, bottom - ring - coverHeight)) else y.coerceIn(top0 - low, top0 - high)
        return max(to, fold).coerceIn(0f, max(end(count), 0f))
    }

    companion object {
        val COLUMNS = 3..6

        /** The most covers a row at all: small search results on a wide stage. */
        const val MOST = 24
        const val TABS_HEIGHT = 64f

        /** What the focus adds to a cover, to a card of the box and to a tool of the bar. */
        val COVER = FocusLook(1.055f, RING.gap, RING.width)
        val CARD = FocusLook(1.03f, RING.gap, RING.width)
        val TOOL = FocusLook(FocusSpacing.PILL.scale, RING.gap, RING.width)
        const val COVER_RATIO = 1.5f
        private const val FADE_TOP = 104f
        private const val FADE_END = 84f
        private const val SMALLEST = 158f
        private const val LEAST_COVERS = 60f
        private const val LEAST_COVER = 160f
        private const val FLAT_HEIGHT = 960f

        /** The kind of a stage: the player's own number of covers belongs to it. */
        fun kind(stage: StageMetrics): String = when {
            stage.stageWidth < Compact.NARROW_STAGE -> "narrow"
            stage.stageHeight < FLAT_HEIGHT -> "flat"
            stage.shape == StageShape.COMPACT -> "compact"
            else -> "wide"
        }
    }
}

/**
 * What the tabs' line shows beside the tools: the first look that fits gives up the shoulder badges, then the counts of the tabs that are not
 * chosen, then the words of the switch. Everything in stage px.
 */
internal data class CloudTabsFit(val badges: Boolean, val counts: Boolean, val words: Boolean) {
    companion object {
        /** The least room between the tabs and the tools. */
        const val GAP = 16f

        /**
         * [tabs]: each tab's width without its count, [counts]: each count's, of which the [chosen] one always shows; [badges]: both badges' width,
         * null where none are shown; [everyCount]: there is room for all counts by design; [words]: the switch with its words; [tools]: the two round ones.
         */
        fun of(room: Float, tabs: List<Float>, counts: List<Float>, chosen: Int, badges: Float?, everyCount: Boolean, words: Float, tools: Float): CloudTabsFit {
            fun width(look: CloudTabsFit) = tabs.sum() + (if (look.counts) counts.sum() else counts.getOrElse(chosen) { 0f }) + (if (look.badges) badges ?: 0f else 0f) +
                GAP + tools + if (look.words) words else 60f
            val all = CloudTabsFit(badges != null, everyCount, words = true)
            return listOf(all, all.copy(badges = false), all.copy(badges = false, counts = false), CloudTabsFit(badges = false, counts = false, words = false)).let { looks -> looks.firstOrNull { width(it) <= room } ?: looks.last() }
        }
    }
}
