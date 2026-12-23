package com.limelight.shell.companion

import android.media.AudioAttributes
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.limelight.shell.platform.LocalContext
import com.limelight.utils.DeviceVibrator

/** The device's motor for the touchpad; nothing on a device without one. */
@Composable
internal fun rememberTouchHaptics(): TouchHaptics {
    val context = LocalContext.current.applicationContext
    return remember(context) { DeviceVibrator.get(context)?.takeIf { it.hasVibrator() }?.let(::MotorHaptics) ?: NoTouchHaptics }
}

/**
 * The clicks at full strength (owner, 2026-12-23): one along the way, for a button and for a key, and the heaviest for a tap on the touchpad. The system's whole
 * click, 43 ms on the AYN Thor: the click primitive lasts 7 ms there and is not felt. The effects are made once. Touch usage: they follow the system's touch feedback intensity like the shell's own cues.
 */
private class MotorHaptics(private val motor: Vibrator) : TouchHaptics {
    // The call into the system's vibrator waits for it: on the main thread it held up the finger's next movement. The runs are made once
    private val keyRun = VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK).let { Runnable { play(it) } }
    private val clickRun = VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK).let { Runnable { play(it) } }

    override fun tick() { player.post(keyRun) }
    override fun key() { player.post(keyRun) }
    override fun click() { player.post(clickRun) }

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
