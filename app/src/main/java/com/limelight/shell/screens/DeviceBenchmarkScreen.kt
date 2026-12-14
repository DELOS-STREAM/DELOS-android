package com.limelight.shell.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import com.limelight.R
import com.limelight.binding.video.GpuFit
import com.limelight.shell.LocalShell
import com.limelight.shell.Screen
import com.limelight.shell.platform.BackHandler
import com.limelight.shell.platform.LocalContext
import com.limelight.shell.settings.DeviceBenchmark
import com.limelight.shell.settings.GpuFitStore
import com.limelight.shell.ui.Compact
import com.limelight.shell.ui.FocusSpacing
import com.limelight.shell.ui.PILL_HEIGHT
import com.limelight.shell.ui.Cue
import com.limelight.shell.ui.LocalFeedback
import com.limelight.shell.ui.Figtree
import com.limelight.shell.ui.Glyph
import com.limelight.shell.ui.Hint
import com.limelight.shell.ui.HintBar
import com.limelight.shell.ui.ScreenFooter
import com.limelight.shell.ui.ScreenHeader
import com.limelight.shell.ui.ScreenInsets
import com.limelight.shell.ui.ZoomedBar
import com.limelight.shell.ui.contentArea
import com.limelight.shell.ui.InitialFocus
import com.limelight.shell.ui.LocalDelosColors
import com.limelight.shell.ui.LocalReducedMotion
import com.limelight.shell.ui.pageSlide
import com.limelight.shell.ui.LocalStage
import com.limelight.shell.ui.LogoMark
import com.limelight.shell.ui.PillButton
import com.limelight.shell.ui.SegmentedSwitch
import com.limelight.shell.ui.StatusTone
import com.limelight.shell.ui.Symbol
import com.limelight.shell.ui.Symbols
import com.limelight.shell.ui.ToneDot
import com.limelight.shell.ui.Unbounded
import com.limelight.shell.ui.color
import androidx.compose.ui.layout.layout
import com.limelight.shell.ui.popEntrance
import com.limelight.shell.ui.staggerEntrance
import com.limelight.shell.ui.glass
import com.limelight.shell.ui.isTvDevice
import com.limelight.shell.ui.px
import com.limelight.shell.ui.textResources
import com.limelight.shell.ui.tpx
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Where the device benchmark's page is: measuring, its result, or it could not run. */
private sealed interface BenchPhase {
    data object Running : BenchPhase
    class Done(val outcome: DeviceBenchmarkOutcome) : BenchPhase
    data object Cannot : BenchPhase
}

/**
 * The device benchmark (owner, 2026-12-14; prototype `build/bench-proto/a.html`, variant A): a calm page in the intro's look while
 * DELOS measures DELOS Pearl and DELOS Tide ([runDeviceBenchmark]), then the result in two slides (prototype `f.html`, variant F2): the
 * result per stream size with Continue and Run again, then "Your device" with OK. Continue goes to the second slide and B there back to
 * the first; B elsewhere skips (a run in progress stops); OK and B go [Screen.DeviceBenchmark.back]. Once shown, the start does not
 * offer it again for this benchmark revision. The page moves little while measuring, so it costs the measured chip next to nothing; a
 * TV or reduced motion shows it still.
 */
@Composable
fun DeviceBenchmarkScreen(screen: Screen.DeviceBenchmark) {
    val shell = LocalShell.current
    val context = LocalContext.current
    val res = textResources()
    val store = remember(context) { GpuFitStore(context) }
    var runKey by remember { mutableIntStateOf(0) }
    var phase by remember { mutableStateOf<BenchPhase>(BenchPhase.Running) }
    // The share of the run done, moved on a whole size at a time (the ring shows it)
    var done by remember { mutableFloatStateOf(0f) }
    var label by remember { mutableStateOf("") }
    var secondsLeft by remember { mutableStateOf<Int?>(null) }
    // A finished run waits here until the ring has filled (owner, 2026-12-14: the result must not cut its last move short)
    var finished by remember { mutableStateOf<DeviceBenchmarkOutcome?>(null) }
    // The result's slide: 0 the result, 1 the device it ran on
    var slide by remember { mutableIntStateOf(0) }
    // Whether the result shows its SDR | HDR switch (its hint, X)
    var rangeSwitch by remember { mutableStateOf(false) }
    val stop = remember { AtomicBoolean(false) }
    LaunchedEffect(Unit) { store.markDeviceBenchmarkSeen() }
    LaunchedEffect(runKey) {
        // Debug screen previews show a fixed result instead of measuring (the layout sweep, docs/DESIGN_SYSTEM.md L8)
        DeviceBenchmarkPreview.outcome?.let {
            phase = BenchPhase.Done(it)
            return@LaunchedEffect
        }
        phase = BenchPhase.Running
        slide = 0
        done = 0f
        secondsLeft = null
        stop.set(false)
        val started = System.nanoTime()
        val outcome = runDeviceBenchmark(context) { span, current, size ->
            // Called on the benchmark's thread
            val line = res.getString(R.string.device_benchmark_step_line, stepName(res, current), size.streamWidth.toString() + " × " + size.streamHeight, // l10n-ignore: a resolution's numbers
                res.getString(if (size.tenBit) R.string.device_benchmark_hdr_short else R.string.device_benchmark_sdr_short))
            val now = System.nanoTime()
            val share = span.start
            val elapsed = (now - started) / 1e9f
            androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
                // The ring moves on once a whole size is measured (and after the warm-up and the heat check), so each move has time to
                // finish and rest before the next (owner, 2026-12-14); the line under it names every step
                if (current == GpuFit.Step.PEARL || current == GpuFit.Step.HEAT) done = span.start
                label = line
                secondsLeft = if (share > .05f) (elapsed / share * (1f - share)).roundToInt() else null
            }
            !stop.get()
        }
        if (stop.get()) return@LaunchedEffect
        if (outcome == null) {
            phase = BenchPhase.Cannot
            return@LaunchedEffect
        }
        done = 1f
        finished = outcome
    }
    DisposableEffect(Unit) { onDispose { stop.set(true) } }
    val leave = {
        stop.set(true)
        shell.navigate(screen.back)
    }
    // B leaves from either slide (owner, 2026-12-14: no Back on the device slide; L1 / R1 move between the slides)
    val back: () -> Unit = { leave() }
    BackHandler { back() }
    Box(Modifier.fillMaxSize()) {
        // The content area (L1–L3): the top edge above, the page's own hint bar below, the buttons' focus ring counted (owner,
        // 2026-12-14: Run again stood against the hints)
        val stage = LocalStage.current
        val area = stage.contentArea(ScreenHeader.EDGE, ScreenFooter.PAGE_HINT_BAR, reach = FocusSpacing.PILL.reach(PILL_HEIGHT))
        Box(Modifier.fillMaxSize().padding(top = area.top.px, bottom = area.bottom.px), contentAlignment = Alignment.Center) {
            when (val p = phase) {
                BenchPhase.Running -> RunningPage(done, label, secondsLeft) {
                    finished?.let {
                        finished = null
                        phase = BenchPhase.Done(it)
                    }
                }
                is BenchPhase.Done -> DonePage(p.outcome, slide, rangeSwitch, onRangeSwitch = { rangeSwitch = it }, onSlide = { slide = it },
                    onDone = leave, onAgain = { runKey++ })
                BenchPhase.Cannot -> CannotPage(onContinue = leave)
            }
        }
        val hints = when (phase) {
            BenchPhase.Running -> listOf(Hint(Glyph.B, res.getString(R.string.device_benchmark_skip), tappable = true))
            is BenchPhase.Done -> if (slide == 1) listOf(Hint(Glyph.L1, res.getString(R.string.device_benchmark_results)),
                Hint(Glyph.A, res.getString(R.string.device_details_ok)))
            else listOfNotNull(Hint(Glyph.L2, res.getString(R.string.device_benchmark_frame_rate), pair = Glyph.R2),
                Hint(Glyph.R1, res.getString(R.string.device_details_your_device)),
                // Only while the result shows one range with its switch
                if (rangeSwitch) Hint(Glyph.X, res.getString(R.string.device_benchmark_sdr_short) + " / " + // l10n-ignore: a separator
                    res.getString(R.string.device_benchmark_hdr_short)) else null,
                Hint(Glyph.A, res.getString(R.string.shell_hint_select)), Hint(Glyph.B, res.getString(R.string.device_benchmark_skip), tappable = true))
            BenchPhase.Cannot -> listOf(Hint(Glyph.A, res.getString(R.string.device_benchmark_continue)))
        }
        val note = when (phase) {
            BenchPhase.Running -> res.getString(R.string.device_benchmark_note_running)
            is BenchPhase.Done -> res.getString(if (slide == 1) R.string.device_details_benchmark_footer else R.string.device_benchmark_note_done)
            BenchPhase.Cannot -> null
        }
        // Zoomed by the interface scale like the shell's hint bar, so ScreenFooter.PAGE_HINT_BAR holds its height
        ZoomedBar(stage.textScale) {
            HintBar(hints, note, Modifier.align(Alignment.BottomCenter).padding(ScreenInsets.PAGE_HINT_LIFT.px), onTap = { back() })
        }
    }
}

private fun stepName(res: com.limelight.shell.platform.ShellText, step: GpuFit.Step): String = res.getString(when (step) {
    GpuFit.Step.WARMUP -> R.string.device_benchmark_step_warmup
    GpuFit.Step.PEARL -> R.string.title_sgsr
    GpuFit.Step.TIDE -> R.string.title_frame_generation
    GpuFit.Step.PRESENT -> R.string.device_benchmark_step_present
    GpuFit.Step.HEAT -> R.string.device_benchmark_step_heat
})

/** The orbit's radius in the 500 px box, as in the prototype. */
private const val RING_R = 226f

/** After a move the ring rests at least this long before the next one. */
private const val STEP_REST_MS = 400L

/** The ring's spring ends this close to its target (a share of the ring, well under a pixel). */
private const val RING_SETTLED = .0001f

/** Measuring: the mark in an orbit ring that fills with the progress, the kicker, the step, a thin bar and the time left. */
@Composable
private fun RunningPage(done: Float, label: String, secondsLeft: Int?, onFull: () -> Unit) {
    val colors = LocalDelosColors.current
    val context = LocalContext.current
    val still = LocalReducedMotion.current || remember(context) { isTvDevice(context) }
    val res = textResources()
    // Step by step, every move animated (owner, 2026-12-14): when a step is done the arc moves on to the share finished so far on the
    // design system's step spring (Motion.STEP_*), slow, overshooting a little and settling back. A move always runs to its end before
    // the next one starts (never redirected halfway); steps that finished meanwhile are joined into that next move
    val current by androidx.compose.runtime.rememberUpdatedState(done)
    val arc = remember { androidx.compose.animation.core.Animatable(0f, RING_SETTLED) }
    LaunchedEffect(still) {
        androidx.compose.runtime.snapshotFlow { current }.collect { target ->
            if (target <= arc.value) return@collect
            if (still) arc.snapTo(target)
            else {
                // The default Float threshold (0.01) would end the spring a whole percent of the ring early, a visible snap on its way
                // back from the overshoot: it eases all the way in
                arc.animateTo(target, androidx.compose.animation.core.spring(com.limelight.shell.ui.Motion.STEP_DAMPING, com.limelight.shell.ui.Motion.STEP_STIFFNESS,
                    visibilityThreshold = RING_SETTLED))
                kotlinx.coroutines.delay(STEP_REST_MS)
            }
            if (target >= 1f) onFull()
        }
    }
    val progress = arc.value
    val turn = rememberInfiniteTransition(label = "benchOrbit")
    val breathe by turn.animateFloat(1f, if (still) 1f else 1.03f, infiniteRepeatable(tween(BREATHE_MS), RepeatMode.Reverse), label = "benchBreathe")
    val spin by turn.animateFloat(0f, if (still) 0f else 360f, infiniteRepeatable(tween(MOTE_TURN_MS, easing = LinearEasing)), label = "benchMotes")
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(500.px).offset(y = (-40).px), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val k = size.minDimension / 500f
                val r = RING_R * k
                // Dust motes on slow orbits (none when still)
                if (!still) MOTES.forEach { m ->
                    val a = ((spin * m.speed + m.phase) % 360f) * PI.toFloat() / 180f
                    val c = center + Offset(cos(a) * m.radius * k, sin(a) * m.radius * k)
                    val tint = if (m.warm) colors.accent else colors.accent.copy(alpha = .35f).compositeOver(Color.White)
                    drawCircle(tint.copy(alpha = m.alpha * .4f), m.size * 1.6f * k, c)
                    drawCircle(tint.copy(alpha = m.alpha), m.size / 2f * k, c)
                }
                drawCircle(colors.line, r, style = Stroke(2f * k))
                val sweep = 360f * progress.coerceIn(0f, 1f)
                if (sweep > 0f) drawArc(
                    Brush.linearGradient(listOf(colors.accent, colors.accent2), start = Offset(0f, size.height), end = Offset(size.width, 0f)),
                    135f, sweep, false, topLeft = center - Offset(r, r), size = androidx.compose.ui.geometry.Size(2 * r, 2 * r),
                    style = Stroke(5f * k, cap = StrokeCap.Round),
                )
                val head = (135f + sweep) * PI.toFloat() / 180f
                val at = center + Offset(cos(head) * r, sin(head) * r)
                drawCircle(colors.accent2.copy(alpha = .25f), 16f * k, at)
                drawCircle(Color.White, 6f * k, at)
            }
            Box(Modifier.graphicsLayer { scaleX = breathe; scaleY = breathe }) { LogoMark(240f) }
        }
        BasicText(res.getString(R.string.device_benchmark_title).uppercase(), Modifier.offset(y = (-34).px),
            style = TextStyle(color = colors.accent, fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 26.tpx, letterSpacing = .32.em))
        Row(Modifier.offset(y = (-12).px).height(44.px), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.px)) {
            ToneDot(StatusTone.BUSY)
            BasicText(label, style = TextStyle(color = colors.text, fontFamily = Figtree, fontWeight = FontWeight.Medium, fontSize = 32.tpx))
        }
        Box(Modifier.offset(y = 16.px).width(640.px).height(6.px).clip(RoundedCornerShape(3.px)).background(colors.surface3)) {
            Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(6.px).clip(RoundedCornerShape(3.px))
                .background(Brush.horizontalGradient(listOf(colors.accent, colors.accent2))))
        }
        Row(Modifier.offset(y = 30.px).width(640.px), horizontalArrangement = Arrangement.SpaceBetween) {
            val meta = TextStyle(color = colors.text3, fontFamily = Figtree, fontSize = 22.tpx)
            BasicText(res.getString(R.string.device_benchmark_percent, (progress * 100f).roundToInt()), style = meta)
            BasicText(secondsLeft?.let { if (it > 0) res.getString(R.string.device_benchmark_left, it) else res.getString(R.string.device_benchmark_finishing) } ?: "", style = meta)
        }
    }
}

/**
 * The result in two slides under their page dots (F2). [slide] 0: "Benchmark done", the stream it was measured for, a glass table per
 * size, HDR and heat, and Run again. [slide] 1: the device it ran on ([DeviceDetailsPage]) with OK ([onDone]). [rangeSwitch]: the result
 * shows its SDR | HDR switch ([onRangeSwitch] reports it), which X toggles.
 */
@Composable
private fun DonePage(outcome: DeviceBenchmarkOutcome, slide: Int, rangeSwitch: Boolean, onRangeSwitch: (Boolean) -> Unit, onSlide: (Int) -> Unit,
                     onDone: () -> Unit, onAgain: () -> Unit) {
    val res = textResources()
    val context = LocalContext.current
    val store = remember(context) { GpuFitStore(context) }
    val shell = LocalShell.current
    val feedback = LocalFeedback.current
    // The result at any common frame rate, starting at the profile's (owner, 2026-12-14): the costs are measured once, so switching
    // only recounts them
    val ownFps = (outcome.stream?.fps ?: DEFAULT_FPS).roundToInt()
    val frameRates = remember(outcome) { DeviceBenchmark.frameRates(ownFps, outcome.display.refreshHz) }
    var shown by remember(outcome) { mutableIntStateOf(ownFps) }
    // Read while the result shows, so the device slide has it at once
    val details = rememberDeviceDetails()
    // L1 / R1 move between the two slides, L2 / R2 the frame rate on the result slide (owner, 2026-12-14)
    DisposableEffect(shell, frameRates, slide) {
        val slides: (Int) -> Unit = { dir ->
            val next = (slide + dir).coerceIn(0, SLIDES - 1)
            if (next != slide) {
                onSlide(next)
                feedback.play(Cue.TAB)
            }
        }
        val rates: (Int) -> Unit = { dir ->
            val next = frameRates[(frameRates.indexOf(shown) + dir).coerceIn(0, frameRates.lastIndex)]
            if (slide == 0 && next != shown) {
                shown = next
                feedback.play(Cue.TAB)
            }
        }
        shell.onShoulder = slides
        shell.onTrigger = rates
        onDispose {
            if (shell.onShoulder === slides) shell.onShoulder = null
            if (shell.onTrigger === rates) shell.onTrigger = null
        }
    }
    val fps = shown.toFloat()
    val multiplier = maxOf(2, outcome.stream?.frameGenMultiplier ?: 2)
    val rows = remember(outcome, shown) {
        DeviceBenchmark.rows(outcome.plan, outcome.result.costs, fps, outcome.display.refreshHz, multiplier, frameRates) { store.base(it) }
    }
    // Every size in SDR and, when measured, HDR (owner, 2026-12-14, prototype E1: SDR above HDR in each cell)
    val twoRanges = rows.any { it.hdr != null }
    // The range a one-range table shows: the own setting's first (HDR when the profile streams HDR); X or a tap switches it
    var hdr by rememberSaveable { mutableStateOf(outcome.plan.own?.tenBit == true) }
    DisposableEffect(shell, slide, rangeSwitch) {
        val toggle: () -> Unit = {
            hdr = !hdr
            feedback.play(Cue.TAB)
        }
        if (slide == 0 && rangeSwitch) shell.onScreenX = toggle
        onDispose { if (shell.onScreenX === toggle) shell.onScreenX = null }
    }
    // The dots stay; the slides glide between them like the tutorial's pages (owner, 2026-12-14: no plain switch, either way). Both
    // slides fill the same height (owner, 2026-12-14): the dots stay at the top, the titles start at one line and the buttons end at
    // one line, so nothing jumps; nothing is clipped while they glide
    val reduced = LocalReducedMotion.current
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        SlideDots(slide, onSlide)
        // The slides reach SLIDE_OVERFLOW further down than their place, so the layer a slide fades in holds the buttons' ring and glow;
        // the slide's content keeps its place (it pads that much at the bottom)
        val overflow = SLIDE_OVERFLOW.px
        AnimatedContent(slide, Modifier.weight(1f).fillMaxWidth().padding(top = BenchmarkResultFit.DOTS_GAP.px).layout { measurable, constraints ->
                val extra = overflow.roundToPx()
                val placeable = measurable.measure(constraints.copy(minHeight = constraints.minHeight + extra, maxHeight = constraints.maxHeight + extra))
                layout(placeable.width, placeable.height - extra) { placeable.place(0, 0) }
            },
            transitionSpec = { pageSlide(targetState > initialState, reduced) using SizeTransform(clip = false) },
            contentAlignment = Alignment.TopCenter, label = "benchmarkSlide") { shownSlide ->
            // While a slide fades it is drawn in its own layer, which cuts whatever reaches past its edge: the buttons stand on the
            // bottom edge, so their focus ring and glow need room inside the slide (owner, 2026-12-14: the button looked cut off)
            Box(Modifier.fillMaxSize().padding(bottom = SLIDE_OVERFLOW.px)) {
                if (shownSlide == 1) {
                    DeviceDetailsPage(res.getString(R.string.device_details_your_device), res.getString(R.string.device_details_benchmark_note), details, onDone,
                        fill = true)
                } else ResultSlide(outcome, rows, twoRanges, hdr, { hdr = it }, onRangeSwitch, shown, ownFps, frameRates, { shown = it }, onAgain)
            }
        }
    }
}

/** Debug screen previews only (`preview_screen benchmark`): a finished result to show instead of running the benchmark. */
internal object DeviceBenchmarkPreview {
    var outcome: DeviceBenchmarkOutcome? = null
}

/**
 * How far a slide reaches below its place for its buttons' focus ring and glow (FocusGlow: 30 down, 80 blur, 1.6 × while pressed) while it
 * fades in its own layer, which cuts everything past its edge.
 */
private const val SLIDE_OVERFLOW = 150f

/** Which results a table shows: SDR above HDR in each cell (E1, W), or one range, one line per cell (A1–A3, and every table without HDR). */
private enum class TableRange { BOTH, SDR, HDR }

/**
 * The result slide: what was measured, the frame rate tabs (L2 / R2), the table, heat and Run again ([onAgain]); R1 is the device slide.
 * Its layout is the first of [BenchmarkResultFit.Layout] that fits the slide's area with full gaps (owner, 2026-12-14; prototype
 * `build/bench-fit-proto/a.html`): the blocks are measured first (their size follows the text and the interface size), then the layout is
 * built from them. In the A layouts the table shows one range, [hdr] or SDR, switched by the SDR | HDR switch ([onRange]; X on the
 * page); [onSwitchShown] tells the page whether the switch is shown (its hint).
 */
@Composable
private fun ResultSlide(outcome: DeviceBenchmarkOutcome, rows: List<DeviceBenchmark.Row>, twoRanges: Boolean, hdr: Boolean, onRange: (Boolean) -> Unit,
                        onSwitchShown: (Boolean) -> Unit, shown: Int, ownFps: Int, frameRates: List<Int>, onShown: (Int) -> Unit, onAgain: () -> Unit) {
    val stage = LocalStage.current
    val res = textResources()
    val focus = remember { FocusRequester() }
    val texts = ResultTexts(
        title = res.getString(R.string.device_benchmark_done),
        note = res.getString(R.string.device_benchmark_done_note, shown, outcome.display.refreshHz.roundToInt(), "%.1f".format(1000f / shown)).let {
            if (shown == ownFps) it else it + " " + res.getString(R.string.device_benchmark_your_fps, ownFps)
        },
        ranges = listOf(res.getString(R.string.device_benchmark_sdr_short), res.getString(R.string.device_benchmark_hdr_short)),
        // The own row names its range when the result has both
        own = res.getString(R.string.device_benchmark_your_setting).let {
            if (twoRanges && outcome.plan.own?.tenBit == true) "$it · ${res.getString(R.string.device_benchmark_hdr_short)}" else it // l10n-ignore: a separator
        },
    )
    val range = if (twoRanges && hdr) TableRange.HDR else TableRange.SDR
    val table = ResultTableData(rows, twoRanges, texts.own)
    val switch: @Composable (Boolean) -> Unit = { measuring ->
        SegmentedSwitch(texts.ranges, if (hdr) 1 else 0, { onRange(it == 1) }, glyph = Glyph.X, keepGlyphRoom = measuring)
    }
    DisposableEffect(Unit) { onDispose { onSwitchShown(false) } }
    SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
        // Stage px → layout px
        val k = stage.dpPerPx * density
        val width = constraints.maxWidth / k - 2f * Compact.SIDE - stage.safe.left - stage.safe.right
        val height = constraints.maxHeight / k
        val noteMax = minOf(BenchmarkResultFit.NOTE_MAX, width)
        // The blocks as they would stand (not placed, never focused: an unplaced node takes no focus), each at its natural size
        val probes = subcompose("probe") {
            ResultProbes(texts, frameRates, outcome.result.heat, table, range, res.getString(R.string.device_benchmark_again)) { switch(true) }
        }
        val placed = probes.mapIndexed { i, probe ->
            probe.measure(if (i == PROBE_NOTE) Constraints(maxWidth = (noteMax * k).roundToInt()) else Constraints())
        }
        fun size(i: Int) = BenchmarkResultFit.Size(placed[i].width / k, placed[i].height / k)
        val blocks = BenchmarkResultFit.Blocks(
            title = size(PROBE_TITLE), note = size(PROBE_NOTE), tabs = size(PROBE_TABS),
            rangeSwitch = if (twoRanges) size(PROBE_SWITCH) else null,
            bothTable = if (twoRanges) size(PROBE_BOTH_TABLE).height else null, oneTable = size(PROBE_ONE_TABLE).height,
            heat = size(PROBE_HEAT), pill = size(PROBE_PILL), sizeColumn = size(PROBE_SIZES).width, oneCell = size(PROBE_ONE_CELLS).width,
            bothCell = if (twoRanges) size(PROBE_BOTH_CELLS).width else size(PROBE_ONE_CELLS).width,
        )
        val fit = BenchmarkResultFit.pick(blocks, width, height)
        val (above, below) = BenchmarkResultFit.gaps(fit, height)
        val tabsWidth = placed[PROBE_TABS].width.toDp()
        val slide = subcompose("slide") {
            ResultLayout(fit, above, below, texts, noteMax, tabsWidth, frameRates, shown, onShown, table, range, outcome.result.heat,
                if (twoRanges) switch else null, focus, onAgain)
            SideEffect { onSwitchShown(twoRanges && fit.layout.oneRange) }
        }.map { it.measure(constraints) }
        layout(constraints.maxWidth, constraints.maxHeight) { slide.forEach { it.place(0, 0) } }
    }
}

/** The result slide's texts: [own] is the own size's tag. */
private class ResultTexts(val title: String, val note: String, val ranges: List<String>, val own: String)

/** What a result table shows: [rows], whether they carry HDR results ([twoRanges]) and the own size's tag ([own]). */
private class ResultTableData(val rows: List<DeviceBenchmark.Row>, val twoRanges: Boolean, val own: String)

/** The order of [ResultProbes]' blocks. */
private const val PROBE_TITLE = 0
private const val PROBE_NOTE = 1
private const val PROBE_TABS = 2
private const val PROBE_HEAT = 3
private const val PROBE_PILL = 4
private const val PROBE_ONE_TABLE = 5
private const val PROBE_ONE_CELLS = 6
private const val PROBE_SIZES = 7
private const val PROBE_BOTH_TABLE = 8
private const val PROBE_BOTH_CELLS = 9
private const val PROBE_SWITCH = 10

/**
 * The result slide's blocks for measuring only (in the PROBE_ order): the title, the note, the frame rate row, the heat line, Run again,
 * the one-line table, the widest one-line cell or tool heading, the widest size or own tag; with HDR also the E1 table, its widest
 * SDR / HDR line and the switch (with its glyph whatever the input, so the layout does not change with it).
 */
@Composable
private fun ResultProbes(texts: ResultTexts, frameRates: List<Int>, heat: Float, table: ResultTableData, range: TableRange, again: String,
                         switch: @Composable () -> Unit) {
    val res = textResources()
    BasicText(texts.title, style = titleStyle(start = false))
    BasicText(texts.note, style = noteStyle(start = false))
    Row(verticalAlignment = Alignment.CenterVertically) {
        ShoulderLabel("L2")
        frameRates.forEach { rate -> TabPill(null, res.getString(R.string.device_benchmark_fps, rate), false, Modifier.padding(horizontal = 5.px)) {} }
        ShoulderLabel("R2")
    }
    HeatLine(heat)
    PillButton(again, Symbols.REFRESH, {})
    val wide = BenchmarkResultFit
    ResultTable(table, range, wide.WIDE_FIRST, wide.WIDE_COLUMN, wide.WIDE_PADDING)
    Column {
        TOOLS.forEach { (icon, name) -> ToolHeading(icon, name) }
        val ranges = if (table.twoRanges) listOf(TableRange.SDR, TableRange.HDR) else listOf(TableRange.SDR)
        table.rows.forEach { row -> ranges.forEach { r -> cells(row, r).forEach { ResultCell(it) } } }
    }
    Column {
        table.rows.forEach { SizeText(it) }
        Tag(table.own)
    }
    if (table.twoRanges) {
        ResultTable(table, TableRange.BOTH, wide.WIDE_FIRST, wide.WIDE_COLUMN, wide.WIDE_PADDING)
        Column {
            TOOLS.forEach { (icon, name) -> ToolHeading(icon, name) }
            table.rows.forEach { row ->
                cells(row, TableRange.SDR).zip(cells(row, TableRange.HDR)).forEach { (sdr, high) ->
                    RangeLine(texts.ranges[0], sdr)
                    RangeLine(texts.ranges[1], high)
                }
            }
        }
        switch()
    }
}

/**
 * The result slide as [fit] builds it: E1 and the A layouts stacked (heading, [above], table, [below], the foot), W side by side. The
 * table's range is [range] in the A layouts, both in E1 and W; [switch] is null without HDR.
 */
@Composable
private fun ResultLayout(fit: BenchmarkResultFit.Fit, above: Float, below: Float, texts: ResultTexts, noteMax: Float, tabsWidth: Dp,
                         frameRates: List<Int>, shown: Int, onShown: (Int) -> Unit, table: ResultTableData, range: TableRange, heat: Float,
                         switch: (@Composable (Boolean) -> Unit)?, focus: FocusRequester, onAgain: () -> Unit) {
    val res = textResources()
    val layout = fit.layout
    // Back from the device slide, and after a change between the stacked and the side by side layout (a new button), Run again has the focus
    InitialFocus(focus, key = layout == BenchmarkResultFit.Layout.W)
    val shownRange = if (layout.oneRange) range else if (table.twoRanges) TableRange.BOTH else TableRange.SDR
    val heading: @Composable (Boolean, Boolean) -> Unit = { start, withSwitch ->
        ResultHeading(texts, noteMax, start, tabsWidth, frameRates, shown, onShown, if (withSwitch && switch != null) {
            { switch(false) }
        } else null)
    }
    val resultTable: @Composable () -> Unit = {
        ResultTable(table, shownRange, fit.first, fit.column, fit.padding, Modifier.staggerEntrance(2, baseDelay = 0, step = ENTRANCE_STEP))
    }
    val heatLine: @Composable () -> Unit = { Box(Modifier.staggerEntrance(3, baseDelay = 0, step = ENTRANCE_STEP)) { HeatLine(heat) } }
    // No button glyph in the pill (owner, 2026-12-14): the hint bar names A and B; no Continue, R1 is the device slide
    val again: @Composable () -> Unit = {
        Box(Modifier.popEntrance(4, baseDelay = 0, step = ENTRANCE_STEP)) {
            PillButton(res.getString(R.string.device_benchmark_again), Symbols.REFRESH, onAgain, Modifier.focusRequester(focus))
        }
    }
    if (layout == BenchmarkResultFit.Layout.W) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(BenchmarkResultFit.SPLIT_GAP.px, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.Start) {
                heading(true, false)
                Spacer(Modifier.height(BenchmarkResultFit.SPLIT_STACK.px))
                again()
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                resultTable()
                Spacer(Modifier.height(BenchmarkResultFit.HEAT_GAP.px))
                heatLine()
            }
        }
        return
    }
    // Stacked: the free height shared between the two gaps (as SpaceBetween), neither below its floor
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        heading(false, layout.switchInHeadingRow())
        Spacer(Modifier.height(above.px))
        resultTable()
        if (layout == BenchmarkResultFit.Layout.E1 || layout == BenchmarkResultFit.Layout.A3) {
            Spacer(Modifier.height(BenchmarkResultFit.HEAT_GAP.px))
            heatLine()
        }
        Spacer(Modifier.height(below.px))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(BenchmarkResultFit.FOOT_GAP.px)) {
            if (layout == BenchmarkResultFit.Layout.A1 || layout == BenchmarkResultFit.Layout.A2) heatLine()
            if (layout == BenchmarkResultFit.Layout.A3 && switch != null) Box(Modifier.staggerEntrance(3, baseDelay = 0, step = ENTRANCE_STEP)) { switch(false) }
            again()
        }
    }
}

/** A1 and A2 put the switch in the heading's frame rate row; A3 beside Run again. */
private fun BenchmarkResultFit.Layout.switchInHeadingRow(): Boolean = this == BenchmarkResultFit.Layout.A1 || this == BenchmarkResultFit.Layout.A2

/**
 * The title, the note (wrapped at [noteMax]) and the frame rate tabs ([tabsWidth] wide), centred or along the [start] edge (W); [switch]
 * stands after the tabs behind a thin divider (A1, A2).
 */
@Composable
private fun ResultHeading(texts: ResultTexts, noteMax: Float, start: Boolean, tabsWidth: Dp, frameRates: List<Int>, shown: Int, onShown: (Int) -> Unit,
                          switch: (@Composable () -> Unit)?) {
    val colors = LocalDelosColors.current
    val stage = LocalStage.current
    val res = textResources()
    Column(horizontalAlignment = if (start) Alignment.Start else Alignment.CenterHorizontally) {
        BasicText(texts.title, Modifier.staggerEntrance(0, baseDelay = 0, step = ENTRANCE_STEP), style = titleStyle(start))
        BasicText(texts.note, Modifier.padding(top = BenchmarkResultFit.TITLE_NOTE.px).widthIn(max = noteMax.px)
            .staggerEntrance(1, baseDelay = 0, step = ENTRANCE_STEP), style = noteStyle(start))
        Row(Modifier.padding(top = BenchmarkResultFit.NOTE_TABS.px).staggerEntrance(2, baseDelay = 0, step = ENTRANCE_STEP),
            verticalAlignment = Alignment.CenterVertically) {
            // The settings' tab row: L2 / R2 badges and the gliding selection (owner, 2026-12-14: the same look as everywhere else), as
            // wide as its tabs
            Box(Modifier.width(tabsWidth)) {
                TabRow(0f, SettingsLayout.TABS_HEIGHT.px, left = 0f, right = stage.stageWidth) {
                    ShoulderLabel("L2")
                    frameRates.forEach { rate ->
                        TabPill(null, res.getString(R.string.device_benchmark_fps, rate), rate == shown, Modifier.padding(horizontal = 5.px)) { onShown(rate) }
                    }
                    ShoulderLabel("R2")
                }
            }
            if (switch != null) {
                Box(Modifier.padding(horizontal = BenchmarkResultFit.SWITCH_MARGIN.px).width(BenchmarkResultFit.SWITCH_DIVIDER.px).height(40.px)
                    .background(colors.line))
                switch()
            }
        }
    }
}

@Composable
private fun titleStyle(start: Boolean) = TextStyle(color = LocalDelosColors.current.text, fontFamily = Unbounded, fontWeight = FontWeight.SemiBold,
    fontSize = 56.tpx, letterSpacing = (-.01).em, textAlign = if (start) TextAlign.Start else TextAlign.Center)

@Composable
private fun noteStyle(start: Boolean) = TextStyle(color = LocalDelosColors.current.text2, fontFamily = Figtree, fontSize = 24.tpx,
    textAlign = if (start) TextAlign.Start else TextAlign.Center)

/** The tools of the table's columns: DELOS Pearl, DELOS Tide and both together. */
private val TOOLS = listOf(Symbols.DELOS_PEARL to R.string.title_sgsr, Symbols.DELOS_TIDE to R.string.title_frame_generation,
    Symbols.UPSCALER to R.string.device_benchmark_both)

/** A row's three cells in [range] (SDR, or HDR where it was measured). */
private fun cells(row: DeviceBenchmark.Row, range: TableRange): List<DeviceBenchmark.Cell> {
    val r = if (range == TableRange.HDR) row.hdr ?: row else row
    return listOf(r.pearl, r.tide, r.both)
}

/**
 * The result's glass table: the size column [first] wide, three result columns [column] wide, [padding] at the sides; rows grow with the
 * interface size. [range] BOTH: SDR above HDR in each cell (owner, 2026-12-14, prototype E1); else one line per cell.
 */
@Composable
private fun ResultTable(table: ResultTableData, range: TableRange, first: Float, column: Float, padding: Float, modifier: Modifier = Modifier) {
    val colors = LocalDelosColors.current
    val res = textResources()
    Column(
        modifier.clip(RoundedCornerShape(34.px)).glass(colors.surface).border(1.px, colors.line, RoundedCornerShape(34.px))
            .padding(horizontal = padding.px, vertical = 16.px),
    ) {
        Row(Modifier.heightIn(min = 58.px), verticalAlignment = Alignment.CenterVertically) {
            BasicText(res.getString(R.string.device_benchmark_stream_size), Modifier.width(first.px), style = headingStyle(), maxLines = 1, softWrap = false)
            TOOLS.forEach { (icon, name) -> Box(Modifier.width(column.px)) { ToolHeading(icon, name) } }
        }
        val ranges = listOf(res.getString(R.string.device_benchmark_sdr_short), res.getString(R.string.device_benchmark_hdr_short))
        table.rows.forEach { row ->
            Box(Modifier.width((first + 3 * column).px).height(1.px).background(colors.line))
            Row(Modifier.heightIn(min = (if (range == TableRange.BOTH) 104f else 80f).px), verticalAlignment = Alignment.CenterVertically) {
                // The own tag under the size (owner, 2026-12-14: beside it, it was squeezed against the first result)
                Column(Modifier.width(first.px), verticalArrangement = Arrangement.spacedBy(6.px)) {
                    SizeText(row)
                    if (row.own) Tag(table.own)
                }
                if (range == TableRange.BOTH) cells(row, TableRange.SDR).zip(cells(row, TableRange.HDR)).forEach { (sdr, high) ->
                    Column(Modifier.width(column.px), verticalArrangement = Arrangement.spacedBy(8.px)) {
                        RangeLine(ranges[0], sdr)
                        RangeLine(ranges[1], high)
                    }
                } else cells(row, range).forEach { cell -> Box(Modifier.width(column.px)) { ResultCell(cell) } }
            }
        }
    }
}

@Composable
private fun headingStyle() = TextStyle(color = LocalDelosColors.current.text2, fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 22.tpx)

/** A tool's column heading: its accent2 icon and name. */
@Composable
private fun ToolHeading(icon: String, name: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.px)) {
        Symbol(icon, 28.tpx, LocalDelosColors.current.accent2)
        BasicText(textResources().getString(name), style = headingStyle(), maxLines = 1, softWrap = false)
    }
}

/** A row's stream size. */
@Composable
private fun SizeText(row: DeviceBenchmark.Row) {
    BasicText("${row.size.streamWidth} × ${row.size.streamHeight}", // l10n-ignore: a resolution's numbers
        style = TextStyle(color = LocalDelosColors.current.text, fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 26.tpx),
        maxLines = 1, softWrap = false)
}

/** One range's line of an E1 cell: its SDR / HDR tag and the result. */
@Composable
private fun RangeLine(range: String, cell: DeviceBenchmark.Cell) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.px)) {
        Tag(range, Modifier.widthIn(min = RANGE_TAG.px), small = true)
        ResultCell(cell)
    }
}

/** Whether the chip holds its speed once warm, or how much slower it gets. */
@Composable
private fun HeatLine(heat: Float) {
    val res = textResources()
    if (heat <= DeviceBenchmark.HEAT_HOLDS) ExtraLine(StatusTone.OK, res.getString(R.string.device_benchmark_heat_holds))
    else ExtraLine(StatusTone.WARN, res.getString(R.string.device_benchmark_heat_slower, ((heat - 1f) * 100f).roundToInt()))
}

/**
 * The result's two slides as the overview's page dots (prototype F2 `.f-dots`): a glass pill in surface2 with a line, a dot per slide, the
 * current one a gold bar that widens on a spring; a tap on a dot goes to its slide.
 */
@Composable
private fun SlideDots(slide: Int, onSlide: (Int) -> Unit) {
    val colors = LocalDelosColors.current
    val reduced = LocalReducedMotion.current
    val shape = RoundedCornerShape(28.px)
    // The settings' L1 / R1 badges beside the dots: they move between the slides (owner, 2026-12-14)
    Row(verticalAlignment = Alignment.CenterVertically) {
    ShoulderLabel("L1")
    Row(
        Modifier.height(BenchmarkResultFit.DOTS.px).clip(shape).glass(colors.surface2).border(1.px, colors.line, shape).padding(horizontal = 21.px),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(SLIDES) { i ->
            val on = i == slide
            val width by androidx.compose.animation.core.animateFloatAsState(if (on) 40f else 12f,
                if (reduced) tween(0) else androidx.compose.animation.core.spring(dampingRatio = .6f, stiffness = 300f), label = "slideDot")
            Box(
                Modifier.height(56.px).width((width + 14f).px).pointerInput(i) { detectTapGestures { if (i != slide) onSlide(i) } },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.height(12.px).width(width.px).clip(RoundedCornerShape(6.px)).background(if (on) colors.accent else colors.text3))
            }
        }
    }
    ShoulderLabel("R1")
    }
}

/** The result's slides: the result and the device. */
private const val SLIDES = 2

/** The SDR / HDR tag's least width in a two-range cell (it grows to fit its text). */
private const val RANGE_TAG = 52f

/** A small pill tag (the own size's "Your setting", a cell's SDR / HDR). */
@Composable
private fun Tag(text: String, modifier: Modifier = Modifier, small: Boolean = false) {
    val colors = LocalDelosColors.current
    BasicText(text, modifier.clip(CircleShape).background(colors.surface3).padding(horizontal = (if (small) 8f else 12f).px, vertical = 3.px),
        style = TextStyle(color = colors.text2, fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 16.tpx, textAlign = TextAlign.Center),
        maxLines = 1, softWrap = false)
}

/**
 * A result in one line at its natural width (E1's cell line, 21 / 17 px): the tone dot, the verdict, its ms or the highest frame rate
 * where it fits.
 */
@Composable
private fun ResultCell(cell: DeviceBenchmark.Cell) {
    val colors = LocalDelosColors.current
    val res = textResources()
    val tone = cell.fit.tone()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.px)) {
        ToneDot(tone)
        BasicText(word(res, cell), style = TextStyle(color = tone.color(), fontFamily = Figtree, fontWeight = FontWeight.Medium, fontSize = 21.tpx),
            maxLines = 1, softWrap = false)
        cell.ms?.takeIf { cell.fit != GpuFit.Fit.TOO_SLOW || cell.maxFps == null }
            ?.let { BasicText(res.getString(R.string.device_benchmark_ms, "%.1f".format(it)), style = TextStyle(color = colors.text3, fontFamily = Figtree, fontSize = 17.tpx),
                maxLines = 1, softWrap = false) }
        // What helps: the highest frame rate offered where it fits
        cell.maxFps?.let { BasicText(res.getString(R.string.device_benchmark_max_fps, it),
            style = TextStyle(color = colors.text2, fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 17.tpx), maxLines = 1, softWrap = false) }
    }
}

@Composable
private fun ExtraLine(tone: StatusTone, text: String) {
    val colors = LocalDelosColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.px)) {
        ToneDot(tone)
        BasicText(text, style = TextStyle(color = colors.text2, fontFamily = Figtree, fontSize = 22.tpx))
    }
}

/** It could not run (no OpenGL ES 3.1 for DELOS Pearl and DELOS Tide): the mark dimmed, why, and Continue. */
@Composable
private fun CannotPage(onContinue: () -> Unit) {
    val colors = LocalDelosColors.current
    val res = textResources()
    val focus = remember { FocusRequester() }
    InitialFocus(focus)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.graphicsLayer { alpha = .7f }) { LogoMark(240f) }
        BasicText(res.getString(R.string.device_benchmark_cannot), Modifier.padding(top = 30.px).staggerEntrance(0, baseDelay = 0, step = ENTRANCE_STEP),
            style = TextStyle(color = colors.text, fontFamily = Unbounded, fontWeight = FontWeight.SemiBold, fontSize = 56.tpx, letterSpacing = (-.01).em, textAlign = TextAlign.Center))
        BasicText(res.getString(R.string.device_benchmark_cannot_note), Modifier.padding(top = 14.px).width(1000.px).staggerEntrance(1, baseDelay = 0, step = ENTRANCE_STEP),
            style = TextStyle(color = colors.text2, fontFamily = Figtree, fontSize = 26.tpx, lineHeight = 1.4.em, textAlign = TextAlign.Center))
        Box(Modifier.padding(top = 48.px).staggerEntrance(2, baseDelay = 0, step = ENTRANCE_STEP)) {
            PillButton(res.getString(R.string.device_benchmark_continue), Symbols.ARROW_FORWARD, onContinue, Modifier.focusRequester(focus), primary = true)
        }
    }
}

private fun GpuFit.Fit.tone(): StatusTone = when (this) {
    GpuFit.Fit.FITS -> StatusTone.OK
    GpuFit.Fit.EDGE -> StatusTone.WARN
    GpuFit.Fit.TOO_SLOW -> StatusTone.BAD
}

private fun word(res: com.limelight.shell.platform.ShellText, cell: DeviceBenchmark.Cell): String = res.getString(when {
    cell.ms == null -> R.string.device_benchmark_no_room
    cell.fit == GpuFit.Fit.FITS -> R.string.device_benchmark_fits
    cell.fit == GpuFit.Fit.EDGE -> R.string.device_benchmark_edge
    else -> R.string.device_benchmark_too_slow
})

/** The result's parts rise in one after another, 80 ms apart (the prototype's `.rise` delays). */
private const val ENTRANCE_STEP = 80

/** A stream that never chose a frame rate is measured as 60 fps. */
private const val DEFAULT_FPS = 60f

/** The mark's slow breath and the motes' turn (the prototype's `--d-breathe` and 9 to 25 s orbits). */
private const val BREATHE_MS = 2400
private const val MOTE_TURN_MS = 20_000

private class Mote(val radius: Float, val size: Float, val alpha: Float, val speed: Float, val phase: Float, val warm: Boolean)

/** The prototype's 26 motes from its fixed seed: radius 150 to 260 px, 1.5 to 5 px, warm (accent) about a third of them. */
private val MOTES: List<Mote> = run {
    var s = 9L
    fun rnd(): Float {
        s = (s * 1664525L + 1013904223L) and 0xFFFFFFFFL
        return s / 4294967296f
    }
    List(26) {
        val warm = rnd() < .35f
        val size = 1.5f + rnd() * 3.5f
        val period = 9f + rnd() * 16f
        val phase = rnd() * 360f
        val radius = 150f + rnd() * 110f
        val alpha = .25f + rnd() * .6f
        Mote(radius, size, alpha, 20f / period, phase, warm)
    }
}
