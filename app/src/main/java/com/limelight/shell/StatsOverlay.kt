package com.limelight.shell

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.limelight.R
import com.limelight.shell.platform.stringResource
import com.limelight.shell.ui.*
import java.util.Locale
import kotlinx.coroutines.delay

private val labels = listOf(
    R.string.stats_overlay_received, R.string.stats_overlay_decoded, R.string.stats_overlay_drawn, R.string.stats_overlay_low,
    R.string.stats_overlay_jitter, R.string.stats_overlay_judder, R.string.stats_overlay_complete, R.string.stats_overlay_host,
    R.string.stats_overlay_decode, R.string.stats_overlay_queue, R.string.stats_overlay_wait, R.string.stats_overlay_handoff,
    R.string.stats_overlay_render, R.string.stats_overlay_upscale, R.string.stats_overlay_generation, R.string.stats_overlay_pyrowave,
    R.string.stats_overlay_colour, R.string.stats_overlay_sharpen, R.string.stats_overlay_rtt, R.string.stats_overlay_variation,
    R.string.stats_overlay_loss, R.string.stats_overlay_target, R.string.stats_overlay_rate, R.string.stats_overlay_repairs,
    R.string.stats_overlay_keyframe, R.string.stats_overlay_resolution, R.string.stats_overlay_codec, R.string.stats_overlay_range,
    R.string.stats_overlay_decoder, R.string.stats_overlay_display, R.string.stats_overlay_vrr, R.string.stats_overlay_game,
    R.string.stats_overlay_encryption,
)

private val pageLabels = listOf(R.string.stats_overlay_cadence, R.string.stats_overlay_timing, R.string.stats_overlay_timing,
    R.string.stats_overlay_timing, R.string.stats_overlay_link, R.string.stats_overlay_recovery, R.string.stats_overlay_picture,
    R.string.stats_overlay_output)

@Composable
internal fun StatsOverlay(s: StreamStats, compact: Boolean, position: StatsPosition, colors: DelosColors, windowGlass: Boolean) {
    val safe = LocalStage.current.safe
    val margin = if (compact) StreamMenuLayout.STATS_COMPACT_INSET else 40f
    val vertical = if (compact) StreamMenuLayout.STATS_COMPACT_INSET else 32f
    val placement = if (windowGlass) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().absolutePadding(
        left = margin.px + safe.left.px, right = margin.px + safe.right.px,
        top = if (position.top) vertical.px + safe.top.px else 0.px,
        bottom = if (position.top) 0.px else vertical.px + safe.bottom.px,
    )
    Box(placement,
        contentAlignment = if (compact) Alignment.Center else if (position.start) Alignment.CenterStart else Alignment.CenterEnd) {
        val shape = RoundedCornerShape(if (compact) 999.px else 18.px)
        val clipped = Modifier.clip(shape)
        val surface = if (windowGlass) clipped else if (compact) clipped.glass(colors.bg.copy(alpha = .72f))
            else clipped.background(colors.bg.copy(alpha = .62f))
        val plate = surface.border(1.px, colors.line, shape)
        val style = TextStyle(color = colors.text, fontFamily = JetBrainsMono, fontSize = (if (compact) 15 else 16).tpx,
            shadow = Shadow(colors.bg, Offset(0f, 1f), 2f))
        val names = labels.map { stringResource(it) }
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val zero = measurer.measure("0", style).size.width
        val gap = with(density) { 12.px.roundToPx() }
        val readingGap = with(density) { 4.px.roundToPx() }
        val labelWidths = remember(names, style, measurer) { names.map { measurer.measure(it, style).size.width } }
        val active = stringResource(R.string.stats_overlay_active)
        val inactive = stringResource(R.string.stats_overlay_inactive)
        val resource = textResources()
        val encrypt = com.limelight.diag.StreamEncryption.last?.shortText(resource)
        val values = remember(s, active, inactive, encrypt, resource) { statsValues(s, active, inactive, encrypt) }
        @Composable fun Reading(metric: StatsMetric, modifier: Modifier = Modifier) {
            Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.px), verticalAlignment = Alignment.CenterVertically) {
                val labelModifier = if (compact) Modifier.width(with(density) { labelWidths[metric.ordinal].toDp() }) else Modifier.weight(1f)
                BasicText(names[metric.ordinal], labelModifier, style.copy(color = colors.text2), maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                BasicText(values[metric.ordinal], Modifier.width(with(density) { (zero * metric.slots).toDp() }),
                    style.copy(textAlign = TextAlign.Right, color = statsColor(metric, s, colors)), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        @Composable fun Heading(id: Int) {
            BasicText(stringResource(id), style = style.copy(color = colors.accent2, fontSize = 12.tpx), maxLines = 1)
        }
        if (compact) {
            val reduceMotion = LocalReducedMotion.current
            BoxWithConstraints(plate.fillMaxWidth().heightIn(min = StreamMenuLayout.STATS_COMPACT_HEIGHT.px).padding(horizontal = 20.px)) {
                val available = with(density) { maxWidth.roundToPx() }
                val sizes = remember(labelWidths, zero, readingGap) {
                    StatsMetric.entries.map { labelWidths[it.ordinal] + zero * it.slots + readingGap }
                }
                val pinWidth = StatsMetric.pins.sumOf { sizes[it.ordinal] }
                val headings = pageLabels.map { stringResource(it) }
                val sectionWidth = headings.maxOf { measurer.measure(it, style.copy(fontSize = 12.tpx)).size.width }
                val pageWidth = available - pinWidth - sectionWidth - 5 * zero - 4 * gap
                val pages = remember(pageWidth, sizes, gap) { statsPages(pageWidth, gap) { sizes[it.ordinal] } }
                var page by remember(pages) { mutableIntStateOf(0) }
                LaunchedEffect(pages) {
                    while (true) {
                        delay(5000)
                        page = (page + 1) % pages.size
                    }
                }
                Row(Modifier.fillMaxWidth().align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(12.px),
                    verticalAlignment = Alignment.CenterVertically) {
                    StatsMetric.pins.forEach { Reading(it) }
                    Crossfade(page, Modifier.weight(1f), animationSpec = tween(if (reduceMotion) 0 else 290)) { index ->
                        val (section, metrics) = pages[index]
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.px), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(with(density) { sectionWidth.toDp() })) { Heading(pageLabels[section]) }
                            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween) {
                                metrics.forEach { Reading(it) }
                            }
                        }
                    }
                    BasicText("${page + 1}/${pages.size}", Modifier.width(with(density) { (5 * zero).toDp() }), // l10n-ignore: page counter
                        style.copy(textAlign = TextAlign.Right, fontSize = 13.tpx, color = colors.text2))
                }
            }
        } else {
            Column(plate.widthIn(max = 764.px).fillMaxWidth().padding(horizontal = 18.px, vertical = 12.px),
                verticalArrangement = Arrangement.spacedBy(6.px)) {
                Row(Modifier.fillMaxWidth().background(colors.accent.copy(alpha = .1f), RoundedCornerShape(10.px)).padding(horizontal = 8.px),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Heading(R.string.stats_overlay_title)
                    BasicText(values[StatsMetric.DRAWN.ordinal], style = style.copy(fontSize = 27.tpx, color = statsColor(StatsMetric.DRAWN, s, colors)))
                }
                Heading(R.string.stats_overlay_trace)
                val intervals = s.measurements?.presentIntervalsMs
                if (intervals == null || intervals.isEmpty()) {
                    Box(Modifier.fillMaxWidth().height(30.px), contentAlignment = Alignment.Center) {
                        BasicText("—", style = style.copy(color = colors.text2)) // l10n-ignore: unavailable data marker
                    }
                } else {
                    Canvas(Modifier.fillMaxWidth().height(30.px)) {
                        val peak = intervals.maxOrNull()?.coerceAtLeast(1f) ?: 1f
                        val step = size.width / 41
                        for (i in 1 until intervals.size) {
                            val x = size.width - (intervals.size - 1 - i) * step
                            drawLine(colors.accent2, Offset(x - step, size.height * (1 - intervals[i - 1] / peak)),
                                Offset(x, size.height * (1 - intervals[i] / peak)), strokeWidth = 1.5f)
                        }
                    }
                }
                @Composable fun Section(title: Int, metrics: List<StatsMetric>) {
                    Column(Modifier.fillMaxWidth()) {
                        Heading(title)
                        metrics.forEach { Reading(it, Modifier.fillMaxWidth().padding(vertical = 1.px)) }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.px)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.px)) {
                        Section(R.string.stats_overlay_cadence, StatsMetric.entries.subList(0, 6))
                        Section(R.string.stats_overlay_link, StatsMetric.entries.subList(18, 25))
                    }
                    Box(Modifier.weight(1f)) { Section(R.string.stats_overlay_timing, StatsMetric.entries.subList(6, 18)) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.px)) {
                    Box(Modifier.weight(1f)) { Section(R.string.stats_overlay_picture, StatsMetric.pages[6]) }
                    Box(Modifier.weight(1f)) { Section(R.string.stats_overlay_output, StatsMetric.pages[7]) }
                }
            }
        }
    }
}

private fun statsColor(metric: StatsMetric, s: StreamStats, colors: DelosColors) = when (when (metric) {
    StatsMetric.DRAWN -> CompactStatsHealth.fps(s.renderingFps, s.shownFps.takeIf { it > 0 } ?: s.fps)
    StatsMetric.LOW -> s.measurements?.presentedOnePercentLowFps?.takeIf { it >= 0 }?.let { CompactStatsHealth.low(it, s.fps) }
    StatsMetric.RTT -> s.networkMs.takeIf { it >= 0 }?.let { CompactStatsHealth.network(it) }
    StatsMetric.LOSS -> s.lossPercent.takeIf { it >= 0 }?.let { CompactStatsHealth.loss(it) }
    else -> null
}) {
    CompactStatsHealth.Level.GOOD -> StatusColors.ok
    CompactStatsHealth.Level.WARNING -> StatusColors.warn
    CompactStatsHealth.Level.ERROR -> StatusColors.bad
    null -> colors.text
}

private fun statsValues(s: StreamStats, active: String, inactive: String, encryption: String?): List<String> { // l10n-ignore
    val m = s.measurements
    val locale = Locale.getDefault()
    fun number(value: Number?, unit: String = "", decimals: Int = 0, cap: Int = 999) = statsNumber(value, decimals, cap, unit, locale)
    fun ms(value: Number?) = number(value, " ms", 1)
    fun fps(value: Number?) = number(value, " fps")
    fun bitrate(value: Float?) = number(value, " Mb/s", 1, 9999)
    return listOf(
        fps(s.incomingFps), fps(m?.decodedFps), fps(s.renderingFps), fps(m?.presentedOnePercentLowFps), ms(m?.jitterMs),
        number(m?.judderPerSecond, " /s"), ms(m?.completeToPresentMs), ms(s.hostMs), ms(m?.decodeMs), ms(m?.queueMs),
        ms(m?.frameWaitMs), ms(m?.handOffMs), ms(m?.renderSyncMs), ms(s.processingMs.takeIf { s.scaleDescription != null }),
        ms(m?.generationMs), ms(s.decodeMs.takeIf { s.backlog != null }), ms(m?.colourMs), ms(s.sharpen?.takeIf { it.gpuTimed }?.passAvgMs),
        ms(s.networkMs), ms(s.networkVarianceMs), number(s.lossPercent, " %", 1, 100),
        bitrate((s.console?.targetKbps ?: m?.targetKbps)?.div(1000f)), bitrate(m?.receiveMbps), number(s.consoleRepairedPerSecond, " /s"),
        number(s.console?.keyframeWaits, cap = 99999), "${s.width}×${s.height}", s.codec, if (s.hdr) "HDR" else "SDR",
        statsDecoderName(s.decoder), number(m?.refreshHz, " Hz"),
        (if (s.vrr) active else inactive).take(4),
        if (s.gameFps >= 0 && s.shownFps >= 0) "${number(s.gameFps)}/${fps(s.shownFps)}" else "—", encryption ?: "—",
    )
}

/** A stable short decoder label for the 14-character slot: the codec framework prefix and the ".decoder" suffix dropped. */
internal fun statsDecoderName(name: String): String = // l10n-ignore: MediaCodec name parts
    name.removePrefix("c2.").removePrefix("OMX.").removeSuffix(".decoder").removeSuffix(".dec")
