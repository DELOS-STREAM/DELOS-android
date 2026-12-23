package com.limelight.shell.companion

import android.media.AudioAttributes
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.InputDevice
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import com.limelight.shell.platform.LocalContext
import com.limelight.utils.DeviceVibrator
import kotlin.math.max
import kotlin.math.roundToInt

/** The device's motor for the touchpad; nothing on a device without one. */
@Composable
internal fun rememberTouchHaptics(): TouchHaptics {
    val context = LocalContext.current.applicationContext
    return remember(context) { DeviceVibrator.get(context)?.takeIf { it.hasVibrator() }?.let(::MotorHaptics) ?: NoTouchHaptics }
}

/**
 * While the touchpad shows, every place the panel measures comes at once. By default the system collects them and hands over one made-up place per frame of
 * the panel, a frame late: the PC's pointer moved in uneven steps.
 */
@Composable
internal fun DirectTouch() {
    val view = LocalView.current
    DisposableEffect(view) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) view.requestUnbufferedDispatch(InputDevice.SOURCE_CLASS_POINTER)
        onDispose { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) view.requestUnbufferedDispatch(InputDevice.SOURCE_CLASS_NONE) }
    }
}

/**
 * The finest tick the motor can play: the low tick or the tick of the system's composed primitives in a few strengths, else the system's tick effect, else a
 * very short pulse. The effects are made once. Touch usage: it follows the system's touch feedback intensity like the shell's own cues.
 */
private class MotorHaptics(private val motor: Vibrator) : TouchHaptics {
    private val primitive: Int? = when {
        plays(Build.VERSION_CODES.S, VibrationEffect.Composition.PRIMITIVE_LOW_TICK) -> VibrationEffect.Composition.PRIMITIVE_LOW_TICK
        plays(Build.VERSION_CODES.R, VibrationEffect.Composition.PRIMITIVE_TICK) -> VibrationEffect.Composition.PRIMITIVE_TICK
        plays(Build.VERSION_CODES.R, VibrationEffect.Composition.PRIMITIVE_CLICK) -> VibrationEffect.Composition.PRIMITIVE_CLICK
        else -> null
    }

    /** From the weakest to the strongest; one where the strength cannot be chosen. */
    private val ticks: Array<VibrationEffect> = when {
        primitive != null -> {
            // A low tick is made to be felt lightly; the plain one is sharper, a click sharper still
            val full = when (primitive) {
                VibrationEffect.Composition.PRIMITIVE_LOW_TICK -> 1f
                VibrationEffect.Composition.PRIMITIVE_TICK -> .6f
                else -> .45f
            }
            Array(STRENGTHS) { VibrationEffect.startComposition().addPrimitive(primitive, full * (it + 1) / STRENGTHS).compose() }
        }
        hasEffect(VibrationEffect.EFFECT_TICK) -> arrayOf(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        motor.hasAmplitudeControl() -> Array(STRENGTHS) { VibrationEffect.createOneShot(PULSE_MS, 120 * (it + 1) / STRENGTHS) }
        else -> arrayOf(VibrationEffect.createOneShot(PULSE_MS, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private val press: VibrationEffect =
        if (plays(Build.VERSION_CODES.R, VibrationEffect.Composition.PRIMITIVE_CLICK)) VibrationEffect.startComposition().addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, PRESS_STRENGTH).compose()
        else VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)

    // The motor needs to come to rest between two ticks, or they blur into a buzz
    override val tickGapMs: Int = max(LEAST_GAP_MS, REST_MS + if (primitive != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) motor.getPrimitiveDurations(primitive)[0] else PULSE_MS.toInt())

    /** The soft half of a click; the plain tick where no strength can be chosen. */
    private val key: VibrationEffect =
        if (plays(Build.VERSION_CODES.R, VibrationEffect.Composition.PRIMITIVE_CLICK)) VibrationEffect.startComposition().addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, KEY_STRENGTH).compose()
        else if (hasEffect(VibrationEffect.EFFECT_TICK)) VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK) else ticks.last()

    // The call into the system's vibrator waits for it: on the main thread it held up the finger's next movement. The runs are made once
    private val tickRuns = Array(ticks.size) { i -> Runnable { play(ticks[i]) } }
    private val pressRun = Runnable { play(press) }
    private val keyRun = Runnable { play(key) }

    override fun tick(strength: Float) { player.post(tickRuns[((strength * ticks.size).roundToInt() - 1).coerceIn(0, ticks.size - 1)]) }
    override fun click() { player.post(pressRun) }
    override fun key() { player.post(keyRun) }

    /** Also asks how long it takes: the AYN Thor's motor says it supports every primitive, gives 0 ms for those it does not have and drops them in silence. */
    private fun plays(since: Int, primitive: Int): Boolean =
        Build.VERSION.SDK_INT >= maxOf(since, Build.VERSION_CODES.R) && motor.areAllPrimitivesSupported(primitive) &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || motor.getPrimitiveDurations(primitive)[0] > 0)

    private fun hasEffect(effect: Int): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R || motor.areEffectsSupported(effect)[0] != Vibrator.VIBRATION_EFFECT_SUPPORT_NO

    // Who vibrates, for Android 13 and later and for the versions before; made once, a tick allocates nothing
    private val touch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH) else null
    private val sonification = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build()

    private fun play(effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && touch != null) motor.vibrate(effect, touch)
        else @Suppress("DEPRECATION") motor.vibrate(effect, sonification)
    }

    private companion object {
        const val STRENGTHS = 5
        const val PULSE_MS = 8L
        const val REST_MS = 12
        const val LEAST_GAP_MS = 24
        const val PRESS_STRENGTH = .7f
        const val KEY_STRENGTH = .45f

        val player by lazy { Handler(HandlerThread("companion-haptics", Process.THREAD_PRIORITY_DISPLAY).apply { start() }.looper) }
    }
}
