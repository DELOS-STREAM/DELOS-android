package com.limelight.shell.ui

/**
 * How many of a tunnel's particles this device draws: all of them, until its GPU is seen not to keep up. Measured on the tunnel's own frames,
 * never by a list of devices: a frame that had to be left out, because the one before it took too long, is late, and too many of those take particles
 * away. They go a few in every frame, so nothing is seen to jump. The next flight tries one step more again: a device may only have been busy. Particles
 * are independent of each other: the first ones of them are as evenly spread as all.
 */
internal class DustBudget(private val all: Int = TunnelScenes.DUST) {
    /** How many to draw now. */
    var count = all
        private set
    private var aim = all
    private var frames = 0
    private var late = 0
    private var settling = SETTLE

    /** A flight begins: its first frames, with a program that is new to the GPU, tell nothing. */
    fun begin() {
        aim = minOf(all, (aim / STEP).toInt())
        count = aim
        settling = SETTLE
        frames = 0
        late = 0
    }

    /** One more frame is due; [behind]: at least one was left out before it. */
    fun frame(behind: Boolean) {
        if (count > aim) count = maxOf(aim, count - all / FADE)
        if (settling > 0) {
            settling--
            return
        }
        frames++
        if (behind) late++
        if (frames < WINDOW) return
        if (late >= WINDOW / 5 && aim > all / LEAST) {
            aim = maxOf(all / LEAST, (aim * STEP).toInt())
            settling = SETTLE
        }
        frames = 0
        late = 0
    }

    private companion object {
        /** One look: about three quarters of a second at 60 Hz. */
        const val WINDOW = 45
        /** Frames that do not count: at the beginning of a flight, and while particles go. */
        const val SETTLE = 30
        const val STEP = .66f
        /** At the least a quarter of them stays, about as many as the tunnels had before. */
        const val LEAST = 4
        const val FADE = 60
    }
}
