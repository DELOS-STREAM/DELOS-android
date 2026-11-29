package com.limelight.shell.ui

/** One cue's buzz: a waveform of on/off timings (ms) and their strength (0 off, 255 full). */
internal class Buzz(val timings: LongArray, val amplitudes: IntArray)

/** Something that can play a [Buzz]: the device's vibrator or one game controller's. */
internal fun interface Rumbler {
    fun play(buzz: Buzz)
}

/**
 * Where the interface haptics of a cue go: the device (its own effect, [device]) and every connected game controller with a
 * vibrator ([controllers], asked on each cue). Cues in [NO_HAPTICS] and the haptics switch off play nothing anywhere.
 *
 * Controllers Android does not know as input devices are not reached: a USB controller run by DELOS's own driver
 * (`binding/input/driver`) belongs to the stream's `UsbDriverService`, which the shell does not bind, so it gets no interface
 * haptics.
 */
internal class CueHaptics(
    private val device: (Cue) -> Unit,
    private val controllers: () -> List<Rumbler>,
) {
    var enabled = true

    fun play(cue: Cue) {
        if (!enabled || cue in NO_HAPTICS) return
        device(cue)
        val buzz = buzzFor(cue) ?: return
        controllers().forEach { it.play(buzz) }
    }

    companion object {
        /**
         * Cues without a buzz: undo (the toast's action), and what the app announces on its own (toasts, a controller coming
         * or going, the end of a stream): a vibration there would feel like a press that did not happen.
         */
        val NO_HAPTICS = setOf(Cue.UNDO, Cue.TOAST_INFO, Cue.TOAST_WARNING, Cue.TOAST_SUCCESS, Cue.PAD_CONNECT, Cue.PAD_DISCONNECT, Cue.STREAM_END)

        /**
         * Rumble motor pulses long enough for a motor to spin up. Tested on the Odin: 40 ms at 70 % cannot be felt, 60 ms at
         * 86 % barely, 80 ms at full strength clearly; 70 / 100 ms at full strength felt too strong, 60 / 80 ms still a bit
         * too much. Controllers have rumble motors too and get the same pulses.
         */
        fun buzzFor(cue: Cue): Buzz? = when (cue) {
            Cue.MOVE, Cue.BACK, Cue.STEP, Cue.TAB, Cue.MENU_OPEN, Cue.MENU_CLOSE -> Buzz(longArrayOf(0, 50), intArrayOf(0, FULL))
            Cue.SELECT, Cue.OPEN, Cue.TOGGLE, Cue.COMPLETE, Cue.SCREENSHOT, Cue.STREAM_START -> Buzz(longArrayOf(0, 70), intArrayOf(0, FULL))
            Cue.ERROR -> Buzz(longArrayOf(0, 60, 80, 60), intArrayOf(0, FULL, 0, FULL))
            else -> null
        }

        const val FULL = 255
    }
}
