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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Stable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import com.limelight.shell.ui.Motion
import com.limelight.shell.ui.fadeEdges
import kotlinx.coroutines.launch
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
import com.limelight.shell.ui.HintKeep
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
    // What the result shows that the hint bar names: its SDR | HDR switch (X), its scrolling groups (D-pad ↑ / ↓)
    var controls by remember { mutableStateOf(ResultControls.NONE) }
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
                is BenchPhase.Done -> DonePage(p.outcome, slide, controls.switch, onControls = { controls = it }, onSlide = { slide = it },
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
                // Only while the result shows one range with its switch, or scrolls its groups (C2)
                if (controls.switch) Hint(Glyph.X, res.getString(R.string.device_benchmark_sdr_short) + " / " + // l10n-ignore: a separator
                    res.getString(R.string.device_benchmark_hdr_short)) else null,
                if (controls.scroll) Hint(Glyph.DPAD_VERTICAL, res.getString(R.string.device_benchmark_scroll)) else null,
                // The focused button shows its A: the first hint a narrow bar leaves out
                Hint(Glyph.A, res.getString(R.string.shell_hint_select), keep = HintKeep.REDUNDANT), Hint(Glyph.B, res.getString(R.string.device_benchmark_skip), tappable = true))
            BenchPhase.Cannot -> listOf(Hint(Glyph.A, res.getString(R.string.device_benchmark_continue)))
        }
        val note = when (phase) {
            BenchPhase.Running -> res.getString(R.string.device_benchmark_note_running)
            // The result slide has no note (owner, 2026-12-14): its bar keeps every button hint
            is BenchPhase.Done -> if (slide == 1) res.getString(R.string.device_details_benchmark_footer) else null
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
 * shows its SDR | HDR switch, which X toggles; [onControls] reports what the result shows.
 */
@Composable
private fun DonePage(outcome: DeviceBenchmarkOutcome, slide: Int, rangeSwitch: Boolean, onControls: (ResultControls) -> Unit, onSlide: (Int) -> Unit,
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
                } else ResultSlide(outcome, rows, twoRanges, hdr, { hdr = it }, onControls, shown, ownFps, frameRates, { shown = it }, onAgain)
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
 * `build/bench-fit-proto/a.html`): each is composed exactly as it would be shown, with its gaps at their floors, and measured (its size
 * follows the fonts, the text and the interface size); when none fits, the one reaching least past the area is shown, never squeezed. In
 * the A layouts the table shows one range, [hdr] or SDR, switched by the SDR | HDR switch ([onRange]; X on the page); C2 scrolls its
 * groups (D-pad ↑ / ↓). [onControls] tells the page which of the two is shown (their hints).
 */
@Composable
private fun ResultSlide(outcome: DeviceBenchmarkOutcome, rows: List<DeviceBenchmark.Row>, twoRanges: Boolean, hdr: Boolean, onRange: (Boolean) -> Unit,
                        onControls: (ResultControls) -> Unit, shown: Int, ownFps: Int, frameRates: List<Int>, onShown: (Int) -> Unit, onAgain: () -> Unit) {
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
    val switch: (@Composable (Boolean) -> Unit)? = if (!twoRanges) null else { measuring ->
        SegmentedSwitch(texts.ranges, if (hdr) 1 else 0, { onRange(it == 1) }, glyph = Glyph.X, keepGlyphRoom = measuring)
    }
    val heat = outcome.result.heat
    DisposableEffect(Unit) { onDispose { onControls(ResultControls.NONE) } }
    SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
        // Stage px → layout px
        val k = stage.dpPerPx * density
        val width = constraints.maxWidth / k - 2f * Compact.SIDE - stage.safe.left - stage.safe.right
        val height = constraints.maxHeight / k
        val noteMax = minOf(BenchmarkResultFit.NOTE_MAX, width)
        // The widest contents of the columns and the frame rate row (not placed, so never seen or focused)
        val probes = subcompose(ResultSlot.PROBE) { ResultProbes(texts, frameRates, table) }.map { it.measure(Constraints()) }
        val cells = BenchmarkResultFit.Cells(sizeColumn = probes[PROBE_SIZES].width / k, oneCell = probes[PROBE_ONE_CELLS].width / k,
            bothCell = if (twoRanges) probes[PROBE_BOTH_CELLS].width / k else null)
        val tabsWidth = probes[PROBE_TABS].width.toDp()
        // C2's groups, each as high as it lays out at its column width (its body shows whole groups and a peek of the next)
        var groups: List<Float> = emptyList()
        // Each layout as it would be shown, its gaps at their floors (C2 with its least body), measured at its natural size; only until
        // one fits
        val needs = BenchmarkResultFit.Layout.entries.asSequence().mapNotNull { BenchmarkResultFit.build(it, cells, width) }.map { fit ->
            val body = if (fit.layout != BenchmarkResultFit.Layout.C2) null else {
                groups = subcompose(ResultSlot.GROUPS) { ResultGroups(table, texts.ranges, fit.column) }.map { it.measure(Constraints()).height / k }
                BenchmarkResultFit.minBody(groups)
            }
            val measured = subcompose(fit.layout) {
                ResultLayout(fit, BenchmarkResultFit.FLOOR_HEAD, BenchmarkResultFit.FLOOR_FOOT, null, body, groups, texts, noteMax, tabsWidth, frameRates,
                    shown, onShown, table, range, heat, switch, null, onAgain)
            }.single().measure(Constraints())
            BenchmarkResultFit.Need(fit, measured.width / k, measured.height / k, give = if (body != null) body - groups.first() else 0f)
        }
        val need = BenchmarkResultFit.choose(needs, width, height)
        // C2's body takes the height left (whole groups and a peek); the rest of it goes to the gaps
        val c2 = need.fit.layout == BenchmarkResultFit.Layout.C2
        val least = if (c2) BenchmarkResultFit.minBody(groups) else 0f
        val body = if (c2) BenchmarkResultFit.body(groups, least + height - need.height) else null
        val (above, below) = BenchmarkResultFit.gaps(need.height - least + (body ?: 0f), height)
        val slideHeight = constraints.maxHeight.toDp()
        val controls = ResultControls(switch = switch != null && need.fit.layout.oneRange, scroll = body != null && body < groups.sum())
        // The shown slide at its natural height: it fills the slide when it fits; when nothing does it runs on below, never squeezed
        val slide = subcompose(ResultSlot.SHOWN) {
            ResultLayout(need.fit, above, below, slideHeight, body, groups, texts, noteMax, tabsWidth, frameRates, shown, onShown, table, range, heat,
                switch, focus, onAgain)
            SideEffect { onControls(controls) }
        }.single().measure(Constraints(minWidth = constraints.maxWidth, maxWidth = constraints.maxWidth))
        layout(constraints.maxWidth, constraints.maxHeight) { slide.place(0, 0) }
    }
}

/** The result slide's own subcomposition slots, besides one per measured [BenchmarkResultFit.Layout]. */
private enum class ResultSlot { PROBE, GROUPS, SHOWN }

/** What the result slide shows besides its table that the page's hint bar names: the SDR | HDR [switch] (X), C2's [scroll] (D-pad ↑ / ↓). */
private data class ResultControls(val switch: Boolean, val scroll: Boolean) {
    companion object {
        val NONE = ResultControls(switch = false, scroll = false)
    }
}

/** The result slide's texts: [own] is the own size's tag. */
private class ResultTexts(val title: String, val note: String, val ranges: List<String>, val own: String)

/** What a result table shows: [rows], whether they carry HDR results ([twoRanges]) and the own size's tag ([own]). */
private class ResultTableData(val rows: List<DeviceBenchmark.Row>, val twoRanges: Boolean, val own: String)

/** The order of [ResultProbes]' blocks. */
private const val PROBE_TABS = 0
private const val PROBE_ONE_CELLS = 1
private const val PROBE_SIZES = 2
private const val PROBE_BOTH_CELLS = 3

/**
 * What the layouts' columns and the heading's frame rate row are sized by, for measuring only (in the PROBE_ order): the frame rate row's
 * natural width, the widest one-line cell or tool heading, the widest size or own tag and, with HDR, the widest SDR / HDR line.
 */
@Composable
private fun ResultProbes(texts: ResultTexts, frameRates: List<Int>, table: ResultTableData) {
    val res = textResources()
    Row(verticalAlignment = Alignment.CenterVertically) {
        ShoulderLabel("L2")
        frameRates.forEach { rate -> TabPill(null, res.getString(R.string.device_benchmark_fps, rate), false, Modifier.padding(horizontal = 5.px)) {} }
        ShoulderLabel("R2")
    }
    Column {
        TOOLS.forEach { (icon, name) -> ToolHeading(icon, name) }
        val ranges = if (table.twoRanges) listOf(TableRange.SDR, TableRange.HDR) else listOf(TableRange.SDR)
        table.rows.forEach { row -> ranges.forEach { r -> cells(row, r).forEach { ResultCell(it) } } }
    }
    Column {
        table.rows.forEach { SizeText(it) }
        Tag(table.own)
    }
    if (table.twoRanges) Column {
        TOOLS.forEach { (icon, name) -> ToolHeading(icon, name) }
        table.rows.forEach { row ->
            cells(row, TableRange.SDR).zip(cells(row, TableRange.HDR)).forEach { (sdr, high) ->
                RangeLine(texts.ranges[0], sdr)
                RangeLine(texts.ranges[1], high)
            }
        }
    }
}

/**
 * The result slide as [fit] builds it: E1, the A layouts and C2 stacked (heading, [above], table, [below], the foot), W side by side,
 * centred in [slideHeight]. The table's range is [range] in the A layouts, both in E1, W and C2; [switch] is null without HDR. C2's
 * groups ([groups] high) scroll in a [body] that high. [focus] null: composed only to be measured (no slide height, no focus, no
 * entrance, the switch at its widest).
 */
@Composable
private fun ResultLayout(fit: BenchmarkResultFit.Fit, above: Float, below: Float, slideHeight: Dp?, body: Float?, groups: List<Float>, texts: ResultTexts,
                         noteMax: Float, tabsWidth: Dp, frameRates: List<Int>, shown: Int, onShown: (Int) -> Unit, table: ResultTableData, range: TableRange,
                         heat: Float, switch: (@Composable (Boolean) -> Unit)?, focus: FocusRequester?, onAgain: () -> Unit) {
    val res = textResources()
    val layout = fit.layout
    val measuring = focus == null
    // C2: the groups' scroll and focus, shared with Run again (D-pad ↑ goes to the last group in view)
    val scroller = if (body != null) rememberGroupScroller(groups.size) else null
    // Back from the device slide, and after a change between the stacked and the side by side layout (a new button), Run again has the focus
    if (focus != null) InitialFocus(focus, key = layout == BenchmarkResultFit.Layout.W)
    val enter: @Composable Modifier.(Int) -> Modifier = { if (measuring) this else staggerEntrance(it, baseDelay = 0, step = ENTRANCE_STEP) }
    val shownRange = if (layout.oneRange) range else if (table.twoRanges) TableRange.BOTH else TableRange.SDR
    val heading: @Composable (Boolean, Boolean) -> Unit = { start, withSwitch ->
        ResultHeading(texts, noteMax, start, tabsWidth, frameRates, shown, onShown, measuring, if (withSwitch && switch != null) {
            { switch(measuring) }
        } else null)
    }
    val resultTable: @Composable () -> Unit = {
        if (body != null && scroller != null) ResultScrollTable(table, texts.ranges, fit, body, groups, scroller, focus, Modifier.enter(2))
        else ResultTable(table, shownRange, fit.first, fit.column, fit.padding, Modifier.enter(2))
    }
    val heatLine: @Composable () -> Unit = { Box(Modifier.enter(3)) { HeatLine(heat) } }
    // No button glyph in the pill (owner, 2026-12-14): the hint bar names A and B; no Continue, R1 is the device slide
    val again: @Composable () -> Unit = {
        Box(if (measuring) Modifier else Modifier.popEntrance(4, baseDelay = 0, step = ENTRANCE_STEP)) {
            PillButton(res.getString(R.string.device_benchmark_again), Symbols.REFRESH, onAgain, when {
                focus == null -> Modifier
                scroller != null && body != null -> Modifier.focusRequester(focus).focusProperties { up = scroller.lastInView(groups, body) }
                else -> Modifier.focusRequester(focus)
            })
        }
    }
    if (layout == BenchmarkResultFit.Layout.W) {
        Row((if (slideHeight != null) Modifier.fillMaxWidth().heightIn(min = slideHeight) else Modifier),
            horizontalArrangement = Arrangement.spacedBy(BenchmarkResultFit.SPLIT_GAP.px, Alignment.CenterHorizontally),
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
    Column(if (measuring) Modifier else Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        heading(false, layout.switchInHeadingRow())
        Spacer(Modifier.height(above.px))
        resultTable()
        if (layout == BenchmarkResultFit.Layout.E1 || layout == BenchmarkResultFit.Layout.A3 || layout == BenchmarkResultFit.Layout.C2) {
            Spacer(Modifier.height(BenchmarkResultFit.HEAT_GAP.px))
            heatLine()
        }
        Spacer(Modifier.height(below.px))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(BenchmarkResultFit.FOOT_GAP.px)) {
            if (layout == BenchmarkResultFit.Layout.A1 || layout == BenchmarkResultFit.Layout.A2) heatLine()
            if (layout == BenchmarkResultFit.Layout.A3 && switch != null) Box(Modifier.enter(3)) { switch(measuring) }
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
                          measuring: Boolean, switch: (@Composable () -> Unit)?) {
    val colors = LocalDelosColors.current
    val stage = LocalStage.current
    val res = textResources()
    val enter: @Composable Modifier.(Int) -> Modifier = { if (measuring) this else staggerEntrance(it, baseDelay = 0, step = ENTRANCE_STEP) }
    Column(horizontalAlignment = if (start) Alignment.Start else Alignment.CenterHorizontally) {
        BasicText(texts.title, Modifier.enter(0), style = titleStyle(start))
        BasicText(texts.note, Modifier.padding(top = BenchmarkResultFit.TITLE_NOTE.px).widthIn(max = noteMax.px).enter(1), style = noteStyle(start))
        Row(Modifier.padding(top = BenchmarkResultFit.NOTE_TABS.px).enter(2), verticalAlignment = Alignment.CenterVertically) {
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

/** How far C2's body reaches past its columns on both sides (its fade's layer would cut the plate, 18 px outside the cells). */
private const val SCROLL_BLEED = 30f

/** C2's focus plate: past the cells at the sides, inside the group above and below, its ring and corner. */
private const val PLATE_OUTSET = 18f
private const val PLATE_INSET = 4f
private const val PLATE_RING = 3f
private const val PLATE_CORNER = 22f

/** C2's scroll position as a thumb: its width, least height and distance from the body's edge. */
private const val THUMB_WIDTH = 4f
private const val THUMB_MIN = 28f
private const val THUMB_INSET = 8f

/**
 * C2's scroll and the focus of its groups: [scroll], a requester per group ([requesters]), the [focused] group (-1: none); [k] is
 * layout px per stage px.
 */
@Stable
private class GroupScroller(count: Int, val scroll: ScrollState, val k: Float) {
    val requesters = List(count) { FocusRequester() }
    var focused by mutableIntStateOf(-1)

    /** The last group wholly in view in a [body] with groups [groups] high: D-pad ↑ from Run again goes there (prototype `c.html`). */
    fun lastInView(groups: List<Float>, body: Float): FocusRequester {
        val offset = scroll.value / k
        var top = 0f
        var last = 0
        groups.forEachIndexed { i, h ->
            if (top + h <= offset + body + 1f) last = i
            top += h
        }
        return requesters[last]
    }
}

@Composable
private fun rememberGroupScroller(count: Int): GroupScroller {
    val scroll = rememberScrollState()
    val k = LocalStage.current.dpPerPx * LocalDensity.current.density
    return remember(count, scroll, k) { GroupScroller(count, scroll, k) }
}

/** C2's groups for measuring only, one node per size. */
@Composable
private fun ResultGroups(table: ResultTableData, ranges: List<String>, column: Float) {
    table.rows.forEachIndexed { i, row -> ResultGroup(row, i, table, ranges, column) }
}

/** One size of C2: a line above all but the first, the size and its own tag, its three cells under it ([column] wide each). */
@Composable
private fun ResultGroup(row: DeviceBenchmark.Row, index: Int, table: ResultTableData, ranges: List<String>, column: Float, modifier: Modifier = Modifier) {
    val colors = LocalDelosColors.current
    Column(modifier.width((3f * column).px)) {
        if (index > 0) Box(Modifier.fillMaxWidth().height(1.px).background(colors.line))
        Column(Modifier.padding(vertical = 12.px)) {
            Row(Modifier.heightIn(min = 34.px), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.px)) {
                SizeText(row)
                if (row.own) Tag(table.own)
            }
            Row(Modifier.padding(top = 8.px), verticalAlignment = Alignment.CenterVertically) {
                if (table.twoRanges) cells(row, TableRange.SDR).zip(cells(row, TableRange.HDR)).forEach { (sdr, high) ->
                    Column(Modifier.width(column.px), verticalArrangement = Arrangement.spacedBy(8.px)) {
                        RangeLine(ranges[0], sdr)
                        RangeLine(ranges[1], high)
                    }
                } else cells(row, TableRange.SDR).forEach { cell -> Box(Modifier.width(column.px)) { ResultCell(cell) } }
            }
        }
    }
}

/**
 * C2's glass table (prototype `c.html`, C2): the tool headings fixed on top, the groups ([groups] high) scrolling in a [body] that high
 * with a fade at the edge that has more behind it and a thin thumb. With [again] (shown, not measured) the groups take the focus: D-pad
 * ↑ from Run again lands on the last group in view, ↑ / ↓ move a plate (fill and gold ring, no glow) that glides between them and keeps
 * the focused group clear of the fades, ↓ past the last returns to [again]; a tap focuses a group, a drag or the wheel scrolls.
 */
@Composable
private fun ResultScrollTable(table: ResultTableData, ranges: List<String>, fit: BenchmarkResultFit.Fit, body: Float, groups: List<Float>,
                              scroller: GroupScroller, again: FocusRequester?, modifier: Modifier = Modifier) {
    val colors = LocalDelosColors.current
    val stage = LocalStage.current
    val feedback = LocalFeedback.current
    val reduced = LocalReducedMotion.current
    val scope = rememberCoroutineScope()
    val scroll = scroller.scroll
    val inner = 3f * fit.column
    val tops = remember(groups) { groups.runningFold(0f) { a, b -> a + b } }
    val total = tops.last()
    val bleed = SCROLL_BLEED.px
    val shape = RoundedCornerShape(34.px)
    Column(modifier.clip(shape).glass(colors.surface).border(1.px, colors.line, shape).padding(horizontal = fit.padding.px, vertical = 16.px)) {
        Row(Modifier.heightIn(min = 58.px), verticalAlignment = Alignment.CenterVertically) {
            TOOLS.forEach { (icon, name) -> Box(Modifier.width(fit.column.px)) { ToolHeading(icon, name) } }
        }
        Box(Modifier.width(inner.px).height(1.px).background(colors.line))
        Box(
            Modifier.width(inner.px).layout { measurable, constraints ->
                val e = bleed.roundToPx()
                val placeable = measurable.measure(constraints.copy(minWidth = constraints.minWidth + 2 * e, maxWidth = constraints.maxWidth + 2 * e))
                layout(placeable.width - 2 * e, placeable.height) { placeable.place(-e, 0) }
            }.height(body.px).fadeEdges(stage, scroll, BenchmarkResultFit.FADE_TOP, BenchmarkResultFit.FADE_BOTTOM),
        ) {
            Box(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = bleed)) {
                // The plate glides to the focused group and fades out when the focus goes back to Run again
                val focused = scroller.focused
                // Where the plate fades out: the group it left
                val lastFocused = remember { IntArray(1) }
                if (focused >= 0) lastFocused[0] = focused
                val at = lastFocused[0].coerceAtMost(groups.lastIndex)
                val glide = if (reduced) snap<Float>() else tween(Motion.ROW_FOCUS, easing = Motion.Glide)
                val plateTop by animateFloatAsState(tops[at], glide, label = "groupPlateTop")
                val plateHeight by animateFloatAsState(groups[at], glide, label = "groupPlateHeight")
                val plateAlpha by animateFloatAsState(if (focused >= 0) 1f else 0f, if (reduced) snap() else tween(Motion.FADE), label = "groupPlate")
                val plateShape = RoundedCornerShape(PLATE_CORNER.px)
                Box(
                    Modifier.offset { androidx.compose.ui.unit.IntOffset(0, ((plateTop + PLATE_INSET) * scroller.k).roundToInt()) }
                        .padding(horizontal = (SCROLL_BLEED - PLATE_OUTSET).px).fillMaxWidth()
                        .height((plateHeight - 2f * PLATE_INSET).coerceAtLeast(0f).px).graphicsLayer { alpha = plateAlpha }
                        .clip(plateShape).background(colors.surface2).border(PLATE_RING.px, colors.accent, plateShape),
                )
                Column {
                    table.rows.forEachIndexed { i, row ->
                        val requesters = scroller.requesters
                        ResultGroup(row, i, table, ranges, fit.column, if (again == null) Modifier else Modifier
                            .focusRequester(requesters[i])
                            .focusProperties {
                                up = if (i > 0) requesters[i - 1] else FocusRequester.Cancel
                                down = if (i < requesters.lastIndex) requesters[i + 1] else again
                                left = FocusRequester.Cancel
                                right = FocusRequester.Cancel
                            }
                            .onFocusChanged { state ->
                                if (state.isFocused) {
                                    if (scroller.focused != i) feedback.play(Cue.MOVE)
                                    scroller.focused = i
                                    val k = scroller.k
                                    val target = BenchmarkResultFit.scrollTo(tops[i], groups[i], scroll.value / k, body, scroll.maxValue / k)
                                    scope.launch { if (reduced) scroll.scrollTo((target * k).roundToInt()) else scroll.animateScrollTo((target * k).roundToInt()) }
                                } else if (scroller.focused == i) scroller.focused = -1
                            }
                            .focusTarget()
                            .pointerInput(i) { detectTapGestures { requesters[i].requestFocus() } })
                    }
                }
            }
            // The position: a thin thumb at the body's edge (while there is more than fits)
            if (total > body) Box(
                Modifier.align(Alignment.TopEnd).padding(end = THUMB_INSET.px)
                    .offset { androidx.compose.ui.unit.IntOffset(0, (scroll.value / (total * scroller.k) * body * scroller.k).roundToInt()) }
                    .width(THUMB_WIDTH.px).height(maxOf(THUMB_MIN, body * body / total).px).clip(RoundedCornerShape(2.px))
                    .background(colors.text3.copy(alpha = .7f)),
            )
        }
    }
}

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
