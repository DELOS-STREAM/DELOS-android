package com.limelight.shell.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.limelight.shell.ui.ContourShape
import com.limelight.shell.ui.LocalDelosColors
import com.limelight.shell.ui.LocalFocusWaves
import com.limelight.shell.ui.LocalStage
import com.limelight.shell.ui.MeshPainter
import com.limelight.shell.ui.Motion
import com.limelight.shell.ui.Symbol
import com.limelight.shell.ui.Unbounded
import com.limelight.shell.ui.inEffectFrames
import com.limelight.shell.ui.px
import com.limelight.shell.ui.tpx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.roundToInt

/** A heading of a settings list: its name and its section's icon. */
@Immutable
internal data class RowHeading(val label: String, val icon: String)

/** The heading's measures, stage px (owner, 2026-12-30): the disc on the rows' outer edge, which is the page title's; the name between the rows' icons and names. */
internal object HeadingLayout {
    const val LINE = 35f
    /** The rows rest this far inside the title's edge, which their focused frame reaches: the heading begins there. */
    const val OUT = 18f
    /** Over a heading that is not the list's first. */
    const val ABOVE = 22f
    const val DISC = 36f
    const val NAME = 54f
    /** What the name leaves free at the right, for the lines to run out. */
    const val AFTER = 38f
    const val TEXT = 24f
    const val ICON = 22f
}

/** How far one heading's lines are. */
private class ContourLife(index: Int) {
    /** Of the way the lines have come in; a list's headings follow each other. */
    var shown = -index * .12f
    var life = 0f
    var age = 99f
    var time = 0f
    var on = false
    /** Read while drawing, so a frame draws the lines alone. */
    val frame = mutableIntStateOf(0)
    var place: LayoutCoordinates? = null

    val moving get() = on || life > 0f || shown < 1f
    val visible get() = place?.let { it.isAttached && !it.boundsInRoot().isEmpty } == true

    fun turn(live: Boolean) {
        if (live && !on) age = 0f
        on = live
    }

    fun step(seconds: Float) {
        time += seconds
        age += seconds
        shown = minOf(1f, shown + seconds / .9f)
        life = (life + if (on) seconds / .6f else -seconds / .7f).coerceIn(0f, 1f)
        frame.intValue++
    }

    /** One picture that does not move. */
    fun stand(live: Boolean) {
        on = live
        shown = 1f
        age = 99f
        time = ContourShape.STILL
        life = if (live) 1f else 0f
        frame.intValue++
    }
}

/**
 * The heading of a section in a settings list, every list of the family: the section's icon in a disc and its name inside three contour lines that run out to
 * the right ([ContourShape]). The section with the focus ([live]) lights up in the platform's colours and its lines move, on screen only; the others rest. They stand still where focus
 * borders do ([LocalFocusWaves]: a TV, reduced motion, Battery Saver). [index]: its place among the list's headings; the first has no room over it.
 */
@Composable
internal fun SettingsHeading(heading: RowHeading, index: Int, live: () -> Boolean) {
    val colors = LocalDelosColors.current
    val stage = LocalStage.current
    val waves = LocalFocusWaves.current
    val contour = remember { ContourLife(index) }
    val shape = remember { ContourShape() }
    val mesh = remember { MeshPainter() }
    val now by rememberUpdatedState(live)
    val lit by remember { derivedStateOf { now() } }
    LaunchedEffect(contour, waves) {
        if (waves == null) snapshotFlow { lit }.collect(contour::stand)
        else inEffectFrames {
            snapshotFlow { lit }.collectLatest { on ->
                contour.turn(on)
                var before = 0L
                var frames = 0
                while (contour.moving) {
                    // Scrolled away or under another page: nothing to draw, and it goes on from there
                    if (frames++ % LOOKS == 0 && (!contour.visible || waves.covered())) { before = 0L; frames = 0; delay(AWAY_MS); continue }
                    withFrameNanos { nanos ->
                        if (before != 0L) contour.step(((nanos - before) / 1e9f).coerceAtMost(.05f))
                        before = nanos
                    }
                }
            }
        }
    }
    var text by remember { mutableStateOf<TextLayoutResult?>(null) }
    val unit = stage.dpPerPx * androidx.compose.ui.platform.LocalDensity.current.density
    // The lines give way softly to the letters: their picture once per name and size, off the main thread
    LaunchedEffect(text, unit) {
        val layout = text ?: return@LaunchedEffect
        val wide = ceil(layout.size.width / unit).toInt() + 2 * MARGIN
        val high = ContourShape.HEIGHT.toInt()
        val picture = ImageBitmap(wide, high)
        Canvas(picture).apply {
            scale(1f / unit, 1f / unit)
            translate(MARGIN * unit, ContourShape.CENTRE * unit - layout.size.height / 2f)
            layout.multiParagraph.paint(this, Color.Black)
        }
        val taken = withContext(Dispatchers.Default) {
            val pixels = picture.toPixelMap()
            ContourShape.around(FloatArray(wide * high) { pixels[it % wide, it / wide].alpha }, wide, high)
        }
        shape.mask(taken, ContourShape.LEFT + HeadingLayout.NAME - MARGIN, wide)
        contour.frame.intValue++
    }
    // The side lines carry a part of the main colour, so that all three stand off a background with contours of its own
    val lines = remember(colors) { intArrayOf(lerp(colors.accent2, colors.accent, .28f).toArgb(), colors.accent.toArgb(), lerp(colors.accent3, colors.accent, .28f).toArgb()) }
    val quiet = remember(colors) { colors.text3.toArgb() }
    val page = remember(colors) { colors.bg.toArgb() }
    val still = waves == null
    val alight by animateFloatAsState(if (lit) 1f else 0f, if (still) snap() else tween(LIGHT_MS, easing = Motion.Ease), label = "headingLight")
    Box(
        Modifier.fillMaxWidth().layout { measurable, c ->
            val out = (HeadingLayout.OUT * unit).roundToInt()
            val placeable = measurable.measure(c.copy(minWidth = c.maxWidth + out, maxWidth = c.maxWidth + out))
            layout(c.maxWidth, placeable.height) { placeable.place(-out, 0) }
        }.height((HeadingLayout.LINE + if (index == 0) 0f else HeadingLayout.ABOVE).px).onPlaced { contour.place = it }
            // A layer of its own: while the lines move, nothing else of the list is drawn again
            .graphicsLayer { }
            .drawBehind {
                contour.frame.intValue
                val layout = text
                if (layout == null || shape.mask == null) return@drawBehind
                shape.size(size.width / unit, HeadingLayout.NAME + layout.size.width / unit)
                shape.build(contour.time, contour.life, contour.age, contour.shown, lines, quiet, page, unit,
                    -ContourShape.LEFT * unit, size.height - (HeadingLayout.LINE / 2f + ContourShape.CENTRE) * unit)
                mesh.draw(this, shape)
            }
            .semantics { heading() },
        contentAlignment = Alignment.BottomStart,
    ) {
        Box(Modifier.fillMaxWidth().height(HeadingLayout.LINE.px), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.size(HeadingLayout.DISC.px).drawBehind {
                drawCircle(colors.text3, alpha = .24f)
                if (alight > 0f) drawCircle(colors.accent, radius = size.minDimension / 2f * (.7f + .3f * alight), alpha = alight)
            }, contentAlignment = Alignment.Center) {
                Symbol(heading.icon, HeadingLayout.ICON.tpx, { colors.text2 }, modifier = Modifier.graphicsLayer { alpha = 1f - alight })
                Symbol(heading.icon, HeadingLayout.ICON.tpx, { colors.onAccent }, filled = true, modifier = Modifier.graphicsLayer { alpha = alight })
            }
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.offset(x = HeadingLayout.NAME.px)) {
                BasicText(heading.label, Modifier.widthIn(max = (maxWidth - (HeadingLayout.NAME + HeadingLayout.AFTER).px).coerceAtLeast(0.dp)), onTextLayout = { text = it }, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = lerp(colors.text.copy(alpha = .8f), colors.text, alight), fontFamily = Unbounded, fontWeight = FontWeight.SemiBold, fontSize = HeadingLayout.TEXT.tpx))
            }
        }
    }
}

private const val LIGHT_MS = 350

/** Every so many frames the heading looks whether it is still on the screen; while it is not, so often. */
private const val LOOKS = 12
private const val AWAY_MS = 200L

/** Around the name in the letters' picture, stage px: past the wider blur. */
private const val MARGIN = 16
