package com.limelight.shell.companion

import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
 * The finest tick the motor can play: the low tick or the tick of the system's composed primitives in a few strengths, else the system's tick effect, else a
 * very short pulse. The effects are made once. Touch usage: it follows the system's touch feedback intensity like the shell's own cues.
 */
private class MotorHaptics(private val motor: Vibrator) : TouchHaptics {
    private val primitive: Int? = when {
        plays(Build.VERSION_CODES.S, VibrationEffect.Composition.PRIMITIVE_LOW_TICK) -> VibrationEffect.Composition.PRIMITIVE_LOW_TICK
        plays(Build.VERSION_CODES.R, VibrationEffect.Composition.PRIMITIVE_TICK) -> VibrationEffect.Composition.PRIMITIVE_TICK
        else -> null
    }

    /** From the weakest to the strongest; one where the strength cannot be chosen. */
    private val ticks: Array<VibrationEffect> = when {
        primitive != null -> {
            // A low tick is made to be felt lightly; the plain one is sharper
            val full = if (primitive == VibrationEffect.Composition.PRIMITIVE_LOW_TICK) 1f else .6f
            Array(STRENGTHS) { VibrationEffect.startComposition().addPrimitive(primitive, full * (it + 1) / STRENGTHS).compose() }
        }
        hasEffect(VibrationEffect.EFFECT_TICK) -> arrayOf(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        motor.hasAmplitudeControl() -> Array(STRENGTHS) { VibrationEffect.createOneShot(PULSE_MS, 120 * (it + 1) / STRENGTHS) }
        else -> arrayOf(VibrationEffect.createOneShot(PULSE_MS, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private val press: VibrationEffect =
        if (plays(Build.VERSION_CODES.R, VibrationEffect.Composition.PRIMITIVE_CLICK)) VibrationEffect.startComposition().addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK).compose()
        else VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)

    // The motor needs to come to rest between two ticks, or they blur into a buzz
    override val tickGapMs: Int = max(LEAST_GAP_MS, REST_MS + if (primitive != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) motor.getPrimitiveDurations(primitive)[0] else PULSE_MS.toInt())

    override fun tick(strength: Float) = play(ticks[((strength * ticks.size).roundToInt() - 1).coerceIn(0, ticks.size - 1)])
    override fun click() = play(press)

    private fun plays(since: Int, primitive: Int): Boolean =
        Build.VERSION.SDK_INT >= maxOf(since, Build.VERSION_CODES.R) && motor.areAllPrimitivesSupported(primitive)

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
    }
}
