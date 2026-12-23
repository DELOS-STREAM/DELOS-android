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
 * Three clicks one can tell apart, all at full strength (owner, 2026-12-23): a short one along the way, a button's and a key's, and the heaviest for a tap on the
 * touchpad. The effects are made once. Touch usage: they follow the system's touch feedback intensity like the shell's own cues.
 */
private class MotorHaptics(private val motor: Vibrator) : TouchHaptics {
    private val tick = clickPrimitive() ?: VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)

    // The call into the system's vibrator waits for it: on the main thread it held up the finger's next movement. The runs are made once
    private val tickRun = Runnable { play(tick) }
    private val keyRun = VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK).let { Runnable { play(it) } }
    private val clickRun = VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK).let { Runnable { play(it) } }

    override fun tick() { player.post(tickRun) }
    override fun key() { player.post(keyRun) }
    override fun click() { player.post(clickRun) }

    /**
     * The shortest whole click; null where the motor has none. Also asks how long it takes: the AYN Thor's motor says it supports every primitive, gives 0 ms for
     * those it does not have (the ticks) and drops them in silence.
     */
    private fun clickPrimitive(): VibrationEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val click = VibrationEffect.Composition.PRIMITIVE_CLICK
        if (!motor.areAllPrimitivesSupported(click)) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && motor.getPrimitiveDurations(click)[0] <= 0) return null
        return VibrationEffect.startComposition().addPrimitive(click, 1f).compose()
    }

    // Who vibrates, for Android 13 and later and for the versions before; made once, a tick allocates nothing
    private val touch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH) else null
    private val sonification = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build()

    private fun play(effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && touch != null) motor.vibrate(effect, touch)
        else @Suppress("DEPRECATION") motor.vibrate(effect, sonification)
    }

    private companion object {
        val player by lazy { Handler(HandlerThread("companion-haptics", Process.THREAD_PRIORITY_DISPLAY).apply { start() }.looper) }
    }
}
