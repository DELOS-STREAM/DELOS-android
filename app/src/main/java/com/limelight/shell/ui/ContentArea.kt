package com.limelight.shell.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * The content area (docs/DESIGN_SYSTEM.md, "Content area and responsive layout", rules L1–L3): the window minus the header, the
 * footer, the display cutout and [ScreenInsets.GAP] of clear space toward both, less the focused element's reach. Every screen,
 * page, layer and card takes its vertical limits from here; none computes its own insets.
 */

/** What is above a screen's content: the status bar, or only the top edge (immersive pages: the intro, the tutorial, the benchmark). */
enum class ScreenHeader { STATUS_BAR, EDGE }

/**
 * What is below a screen's content: the shell's hint bar, a page's own hint bar lifted [ScreenInsets.PAGE_HINT_LIFT] (the tutorial,
 * the benchmark), or only the bottom edge.
 */
enum class ScreenFooter { HINT_BAR, PAGE_HINT_BAR, EDGE }

object ScreenInsets {
    /** The least clear space between the content (with its focus ring) and the header or the footer (L1). */
    const val GAP = Compact.MARGIN

    /** How far a page's own hint bar stands above the bottom edge (its padding), before the interface scale zooms it. */
    const val PAGE_HINT_LIFT = 24f

    /** The header's lower edge from the top of the stage: the cutout, and the status bar zoomed by [textScale]. */
    fun header(header: ScreenHeader, textScale: Float, safeTop: Float): Float =
        safeTop + if (header == ScreenHeader.STATUS_BAR) Compact.STATUS_BAR * textScale else 0f

    /** The footer's upper edge from the bottom of the stage: the cutout, and the hint bar (and a page bar's lift) zoomed by [textScale]. */
    fun footer(footer: ScreenFooter, textScale: Float, safeBottom: Float): Float = safeBottom + when (footer) {
        ScreenFooter.HINT_BAR -> Compact.HINT_BAR * textScale
        ScreenFooter.PAGE_HINT_BAR -> (PAGE_HINT_LIFT + Compact.HINT_BAR) * textScale
        ScreenFooter.EDGE -> 0f
    }
}

/**
 * Where content may go, as distances from the stage's top and bottom edges (stage px), for a block whose focused element reaches
 * [reach] past its edge: [top] and [bottom] already hold the header or footer, the cutout, [ScreenInsets.GAP] and that reach.
 */
data class ContentArea(val top: Float, val bottom: Float, val stageHeight: Float) {
    /** The height left for content. */
    val height: Float get() = (stageHeight - top - bottom).coerceAtLeast(0f)

    /** Whether a block [blockHeight] high fits with full gaps (L4): otherwise the screen switches to another layout variant (L6). */
    fun fits(blockHeight: Float): Boolean = blockHeight <= height
}

/** The [ContentArea] of a stage [stageHeight] high with [header] and [footer], for content whose focused element reaches [reach]. */
fun contentArea(
    stageHeight: Float, textScale: Float, safeTop: Float, safeBottom: Float,
    header: ScreenHeader, footer: ScreenFooter, reach: Float = 0f,
): ContentArea = ContentArea(
    top = ScreenInsets.header(header, textScale, safeTop) + ScreenInsets.GAP + reach,
    bottom = ScreenInsets.footer(footer, textScale, safeBottom) + ScreenInsets.GAP + reach,
    stageHeight = stageHeight,
)

/** This stage's [ContentArea]. */
fun StageMetrics.contentArea(header: ScreenHeader, footer: ScreenFooter, reach: Float = 0f): ContentArea =
    contentArea(stageHeight, textScale, safe.top, safe.bottom, header, footer, reach)

/**
 * Pads a full-size host to this stage's content area: its top and bottom limits for content whose focused element reaches [reach] (a
 * centred column, card or dialog between the status bar and the hint bar).
 */
@Composable
fun Modifier.contentAreaPadding(
    header: ScreenHeader = ScreenHeader.STATUS_BAR, footer: ScreenFooter = ScreenFooter.HINT_BAR, reach: Float = 0f,
): Modifier {
    val area = LocalStage.current.contentArea(header, footer, reach)
    return padding(top = area.top.px, bottom = area.bottom.px)
}
