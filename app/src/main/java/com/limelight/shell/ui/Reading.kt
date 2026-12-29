package com.limelight.shell.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer

/**
 * A value that is measured while the player looks: a small [Spinner] until [text] is there, which then fades in in its place, with [tone]'s dot before it.
 * [widest]: the longest texts it may have; it always takes the room of the longest, so nothing beside it moves.
 */
@Immutable
data class Reading(val text: String?, val tone: StatusTone? = null, val widest: List<String>)

@Composable
fun ReadingView(reading: Reading, style: TextStyle, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val k = stageUnit()
    val figures = style.copy(fontFeatureSettings = "tnum")
    val room = remember(reading.widest, figures, k) { reading.widest.maxOf { measurer.measure(it, figures, maxLines = 1, softWrap = false).size.width } / k + 1f }
    val shown by animateFloatAsState(if (reading.text != null) 1f else 0f, tween(Motion.FADE, easing = Motion.Ease), label = "reading")
    Box(modifier.width((room + READING_DOT).px), contentAlignment = Alignment.CenterEnd) {
        if (reading.text == null) Spinner(READING_SPINNER)
        else Row(Modifier.graphicsLayer { alpha = shown }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.px)) {
            if (reading.tone != null) ToneDot(reading.tone)
            BasicText(reading.text, maxLines = 1, softWrap = false, style = figures)
        }
    }
}

/** The room of the dot and its gap before the longest text. */
private const val READING_DOT = 26f
private const val READING_SPINNER = 26f
