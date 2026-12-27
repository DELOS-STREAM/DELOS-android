package com.limelight.shell.xbox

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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.limelight.shell.settings.Appearance
import com.limelight.shell.ui.LocalStage
import com.limelight.shell.ui.TvLook
import com.limelight.shell.ui.inEffectFrames
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the wave keeps while the shell runs: its clock, which never starts over, and the zones it is calm in. Main thread. */
internal object XboxWaveState {
    var seconds = 0.0

    val calm = WaveCalm()

    /** Counts the changes of the zones, which a still picture is drawn again for. */
    var changes by mutableIntStateOf(0)
        private set

    /** The texts without a surface stand in [boxes] (stage px) from now on; [still]: nothing moves here, so nothing fades. */
    fun calmAround(boxes: List<Rect>, still: Boolean) {
        calm.show(boxes, still)
        changes++
    }
}

/**
 * The XBOX side's background ([XboxWave]), at most about 30 times a second. A TV and reduced motion show one still picture of it, and so
 * does a device before Android 13, which has no shader for it: there it is worked out once off the main thread and only the base colour
 * shows until it is ready.
 */
@Composable
internal fun XboxBackground(appearance: Appearance, modifier: Modifier = Modifier) {
    val stage = LocalStage.current
    val state = XboxWaveState
    val drawn = remember { XboxWaveShader.available }
    val moves = drawn && !appearance.reducedMotion && !TvLook.on
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(moves) {
        if (!moves) return@LaunchedEffect
        inEffectFrames {
            var last = 0L
            var shown = 0L
            while (true) {
                withFrameNanos { now ->
                    if (last != 0L) state.seconds += min((now - last) / 1e9, .1)
                    last = now
                    if (now - shown >= XboxWave.FRAME_NANOS) {
                        state.calm.advance(min((now - shown) / 1e9f, .1f))
                        shown = now
                        tick++
                    }
                }
            }
        }
    }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    if (!drawn) LaunchedEffect(size, stage, appearance.dark, state.changes) {
        if (size.width == 0 || size.height == 0) return@LaunchedEffect
        val aspect = size.height.toFloat() / size.width
        val wave = XboxWavePicture(stage.stageWidth, stage.stageWidth * aspect, XboxWave.STILL, appearance.dark, state.calm)
        picture = withContext(Dispatchers.Default) { waveBitmap(wave.render(size.width, size.height), size.width, size.height) }
    }
    Canvas(modifier.fillMaxSize().onSizeChanged { size = it }) {
        // Subscribes the drawing to the throttled clock and to the zones
        if (moves) tick else state.changes
        val still = picture
        if (still != null) {
            drawImage(still)
            return@Canvas
        }
        val k = stage.dpPerPx * density
        if (drawn) scale(k, k, pivot = Offset.Zero) {
            XboxWaveShader.draw(this, this@Canvas.size.width / k, this@Canvas.size.height / k,
                if (moves) state.seconds.toFloat() else XboxWave.STILL, appearance.dark, state.calm)
        } else drawRect(XboxWave.base(appearance.dark))
    }
}
