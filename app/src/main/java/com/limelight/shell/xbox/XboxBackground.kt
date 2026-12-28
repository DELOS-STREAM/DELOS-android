package com.limelight.shell.xbox

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.limelight.shell.settings.Appearance
import com.limelight.shell.ui.HeroBitmaps
import com.limelight.shell.ui.LocalStage
import com.limelight.shell.ui.TvLook
import com.limelight.shell.ui.inEffectFrames
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The wave's clock while the shell runs: it never starts over. Main thread. */
internal object XboxWaveState {
    var seconds = 0.0
}

/** What the cloud's page asks of the background: the wave lies over the focused game's picture, in the hues of its cover. Main thread. */
internal object XboxCloudBackdrop {
    var shown by mutableStateOf(false)

    /** The focused game's key in [HeroBitmaps]. */
    var game by mutableStateOf<String?>(null)

    /** How strong the wave is over a picture: it lights a dark one up and tones a light one down, and leaves it readable. */
    fun strength(dark: Boolean) = if (dark) .5f else .75f

    /** The page comes and goes over this time, the hues change from game to game as the picture does. */
    const val COMES = 700
    const val TURNS = 900
}

/**
 * The XBOX side's background ([XboxWave]), at most about 30 times a second. A TV and reduced motion show one still picture of it, and so
 * does a device before Android 13, which has no shader for it: there it is worked out once off the main thread and only the base colour
 * shows until it is ready. Under the cloud's page it lies over the game background ([XboxCloudBackdrop]).
 */
@Composable
internal fun XboxBackground(appearance: Appearance, modifier: Modifier = Modifier) {
    val stage = LocalStage.current
    val state = XboxWaveState
    val drawn = remember { XboxWaveShader.available }
    val still = appearance.reducedMotion || TvLook.on
    val moves = drawn && !still
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(moves) {
        if (!moves) return@LaunchedEffect
        inEffectFrames {
            var last = 0L
            var shown = 0L
            while (true) {
                withFrameNanos { now ->
                    if (last != 0L) state.seconds += min((now - last) / 1e9, .1) * XboxWave.PACE
                    last = now
                    if (now - shown >= XboxWave.FRAME_NANOS) {
                        shown = now
                        tick++
                    }
                }
            }
        }
    }
    val cloud = XboxCloudBackdrop.shown
    val over = remember { Animatable(if (cloud) 1f else 0f) }
    LaunchedEffect(cloud) { over.animateTo(if (cloud) 1f else 0f, tween(if (still) 0 else XboxCloudBackdrop.COMES)) }
    val hues = XboxCloudBackdrop.game?.takeIf { cloud && appearance.matchGameColors }?.let(HeroBitmaps::coverHues)
    val own = XboxWave.greens(appearance.dark)
    val target = remember(own, cloud, hues) { if (cloud) own.over(1f, hues) else own }
    var greens by remember { mutableStateOf(target) }
    LaunchedEffect(target) {
        val from = greens
        if (still || from.dark != target.dark) greens = target
        else if (from !== target) Animatable(0f).animateTo(1f, tween(XboxCloudBackdrop.TURNS, easing = LinearEasing)) { greens = from.towards(target, value) }
    }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    if (!drawn) LaunchedEffect(size, stage, target) {
        if (size.width == 0 || size.height == 0) return@LaunchedEffect
        val aspect = size.height.toFloat() / size.width
        val wave = XboxWavePicture(stage.stageWidth, stage.stageWidth * aspect, XboxWave.STILL, target)
        picture = withContext(Dispatchers.Default) { waveBitmap(wave.render(size.width, size.height), size.width, size.height) }
    }
    // A layer of its own: a frame of the interface between two ticks, and every glass over it, takes the finished picture, not the shader
    Canvas(modifier.fillMaxSize().onSizeChanged { size = it }
        .graphicsLayer {
            val share = over.value
            alpha = 1f - share * (1f - XboxCloudBackdrop.strength(appearance.dark))
            blendMode = if (share == 0f) BlendMode.SrcOver else if (appearance.dark) BlendMode.Screen else BlendMode.Multiply
            compositingStrategy = if (moves || share > 0f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
        }) {
        // Subscribes the drawing to the throttled clock
        if (moves) tick
        val ready = picture
        if (ready != null) {
            drawImage(ready)
            return@Canvas
        }
        val k = stage.dpPerPx * density
        if (drawn) scale(k, k, pivot = Offset.Zero) {
            XboxWaveShader.draw(this, this@Canvas.size.width / k, this@Canvas.size.height / k, if (moves) state.seconds.toFloat() else XboxWave.STILL, greens)
        } else drawRect(greens.base)
    }
}
