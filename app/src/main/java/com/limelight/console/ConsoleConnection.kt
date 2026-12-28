package com.limelight.console

import com.limelight.nvstream.StreamConnection
import com.limelight.shell.ConsoleStats
import com.limelight.shell.ResultText
import com.limelight.shell.describeConsoleStreamFailure
import com.limelight.shell.platform.SharedPreferences
import com.limelight.shell.platform.ShellText

/**
 * A stream from a game console (PlayStation Remote Play or XBOX), for the stream activity and the stream menu: what a console has beyond
 * [StreamConnection]. Its settings are its own, apart from every PC profile, and the stream menu keeps its changes there.
 */
interface ConsoleConnection : StreamConnection {
    /** This console's settings file. */
    val settings: SharedPreferences

    /** The figures the statistics panel shows for a console stream. */
    fun consoleStats(): ConsoleStats

    /** What the player reads when the start failed at [stage]; [name]: the console's. */
    fun describeFailure(res: ShellText, stage: String, errorCode: Int, name: String, decoderFailed: Boolean): ResultText

    /** What the player reads when the running stream was lost. */
    fun describeEnd(res: ShellText, errorCode: Int): ResultText = describeConsoleStreamFailure(res, null, errorCode)

    /** The name of the page that explains why the stream ended, for a console that has its own (XboxProblem); null: the general result. */
    val problem: String? get() = null

    /**
     * Whether the system's Back, which has no release of its own (a phone's gesture, a TV remote), presses the console's own button too instead of
     * opening the stream menu. The Back key of a controller or a handheld always is that button, for as long as it is held (ControllerHandler).
     */
    val systemBackIsGuide: Boolean get() = false

    /** Set when the stream goes to the background without the player leaving it: a console that can keep its session does. */
    var parkOnStop: Boolean
        get() = false
        set(@Suppress("UNUSED_PARAMETER") value) {}

    /** Whether the microphone is on for this stream (the setting and the permission). */
    val microphoneAvailable: Boolean get() = false
    val microphoneMuted: Boolean get() = true
    fun setMicrophoneMuted(muted: Boolean) {}

    /** Whether gyro aiming is on for this stream; [gyroAimMode] null: this console has none. */
    val gyroAimAvailable: Boolean get() = false
    val gyroAimMode: String? get() = null
    fun setGyroAimMode(mode: String) {}
    /** The sensitivity in use (percent), sideways ([horizontal]) or up and down. */
    fun gyroAimSensitivity(horizontal: Boolean): Int = 100
    fun setGyroAimSensitivity(horizontal: Boolean, percent: Int) {}
}
