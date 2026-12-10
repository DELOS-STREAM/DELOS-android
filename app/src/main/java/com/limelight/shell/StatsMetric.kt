package com.limelight.shell

import java.text.NumberFormat
import java.util.Locale

/** Widths are advances of JetBrains Mono's zero glyph, including the unit. */
internal enum class StatsMetric(val slots: Int) {
    RECEIVED(7), DECODED(7), DRAWN(7), LOW(7), JITTER(9), JUDDER(7),
    TOTAL(8), HOST(8), DECODE(9), QUEUE(9), WAIT(9), HANDOFF(9), RENDER(9),
    UPSCALE(9), GENERATION(9), PYROWAVE(9), COLOUR(9), SHARPEN(9),
    RTT(8), VARIATION(8), LOSS(8), TARGET(11), RECEIVE_RATE(11), REPAIRS(7), KEYFRAME_WAITS(6),
    RESOLUTION(11), CODEC(8), RANGE(7), DECODER(14), DISPLAY(7), VRR(4), GAME_SHOWN(13), ENCRYPTION(12);

    companion object {
        /** On every Compact page (owner, 2026-12-06: the total latency joined them). */
        val pins = listOf(DRAWN, RTT, TOTAL, LOSS)
        val pages = listOf(
            listOf(RECEIVED, DECODED, LOW, JITTER, JUDDER),
            listOf(HOST, DECODE, QUEUE),
            listOf(WAIT, HANDOFF, RENDER, UPSCALE),
            listOf(GENERATION, PYROWAVE, COLOUR, SHARPEN),
            listOf(VARIATION, TARGET, RECEIVE_RATE),
            listOf(REPAIRS, KEYFRAME_WAITS),
            listOf(RESOLUTION, CODEC, RANGE, DECODER),
            listOf(DISPLAY, VRR, GAME_SHOWN, ENCRYPTION),
        )
    }
}

/**
 * Whether a reading can have a value in this stream (owner, 2026-12-10: a reading that cannot is hidden, not shown as a dash): the
 * PC's processing time only when it reports it, the output stage's passes only while they run, the console's figures only in a
 * PlayStation stream, encryption only when known. Readings that are merely not measured yet stay (a dash), and so do the pins.
 */
internal fun statsApplicable(metric: StatsMetric, s: StreamStats, encrypted: Boolean): Boolean = when (metric) {
    StatsMetric.HOST -> s.hostMs >= 0f
    StatsMetric.UPSCALE -> s.scaleDescription != null
    StatsMetric.GENERATION -> s.gameFps >= 0f || (s.measurements?.generationMs ?: -1f) >= 0f
    StatsMetric.GAME_SHOWN -> s.gameFps >= 0f && s.shownFps >= 0f
    StatsMetric.PYROWAVE -> s.backlog != null
    StatsMetric.COLOUR -> s.measurements?.colourMs != null
    StatsMetric.SHARPEN -> s.sharpen?.gpuTimed == true
    StatsMetric.REPAIRS, StatsMetric.KEYFRAME_WAITS -> s.console != null
    StatsMetric.ENCRYPTION -> encrypted
    else -> true
}

/** Preserve page order and section identity when labels or the available width change; [shown] leaves readings out. */
internal fun statsPages(width: Int, gap: Int, maxPerPage: Int = Int.MAX_VALUE, shown: (StatsMetric) -> Boolean = { true },
                        measure: (StatsMetric) -> Int): List<Pair<Int, List<StatsMetric>>> = buildList {
    for ((section, all) in StatsMetric.pages.withIndex()) {
        val metrics = all.filter(shown)
        if (metrics.isEmpty()) continue
        var start = 0
        var used = 0
        for ((i, metric) in metrics.withIndex()) {
            val next = measure(metric)
            if (i > start && (used + gap + next > width || i - start >= maxPerPage)) {
                add(section to metrics.subList(start, i))
                start = i
                used = next
            } else {
                used += if (i == start) next else gap + next
            }
        }
        add(section to metrics.subList(start, metrics.size))
    }
}

/** A valid measured zero is different from an unavailable sample. */
internal fun statsNumber(value: Number?, decimals: Int, limit: Int, unit: String, locale: Locale): String {
    val number = value?.toDouble()?.takeIf { it.isFinite() && it >= 0 } ?: return "—"
    val formatter = NumberFormat.getNumberInstance(locale).apply {
        isGroupingUsed = false
        minimumFractionDigits = if (number > limit) 0 else decimals
        maximumFractionDigits = minimumFractionDigits
    }
    val reading = formatter.format(minOf(number, limit.toDouble()))
    return (if (number > limit) "≥$reading" else reading) + unit
}
