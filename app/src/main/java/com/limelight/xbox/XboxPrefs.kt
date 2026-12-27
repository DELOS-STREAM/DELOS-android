package com.limelight.xbox

import com.limelight.ps.PsPrefs
import com.limelight.shell.platform.Context
import com.limelight.shell.platform.SharedPreferences

/**
 * The XBOX stream settings, separate from every PC profile and from the PlayStation's: their own preferences file. The classic stream keys
 * live here too, so that a stream reads them with `PreferenceConfiguration.readPreferences(context, XboxPrefs.prefs(context))`.
 */
internal object XboxPrefs {
    const val FILE = "xbox_settings"

    const val RESOLUTION = "list_resolution"
    const val FRAME_PACING = "frame_pacing"

    /**
     * Boolean, default false: ask a console for 2560 × 1440 instead of 1920 × 1080. Experimental: it needs an XBOX Series X or S whose own
     * output is set to 1440p or 4K.
     */
    const val EXPERIMENTAL_1440P = "xbox_1440p"

    const val FULL_HD = "1920x1080"
    const val QUAD_HD = "2560x1440"

    /** The rows of the settings, by group. A row is here only when it does something for a console; until the stream exists none but [Group.ACCOUNT]'s does. */
    enum class Group(val keys: List<String>) {
        STREAM(listOf(RESOLUTION, EXPERIMENTAL_1440P, FRAME_PACING)),
        CONTROLS(listOf("checkbox_enable_rumble", "controller_rumble_intensity", "checkbox_flip_face_buttons", "seekbar_deadzone")),
        SOUND(listOf("checkbox_sound_on_device")),
        ACCOUNT(listOf(ACCOUNT_NAME, SIGN_OUT)),
    }

    /** The account's rows are no settings of the file: who is signed in, and the way out. */
    const val ACCOUNT_NAME = "xbox_account"
    const val SIGN_OUT = "xbox_sign_out"

    /** Rows that say something but are not changed by the player: the size follows [EXPERIMENTAL_1440P]. */
    val READ_ONLY = setOf(RESOLUTION, ACCOUNT_NAME)

    /** The pacing modes of a console stream: a console has no pacing timer of ours either. */
    val PACING_MODES = PsPrefs.FRAME_PACING

    /** The settings file, with what a console streams written the first time: 1080p, 60 frames, H.264, no HDR (the classic keys' own defaults are a PC's). */
    fun prefs(context: Context): SharedPreferences {
        val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        if (!prefs.contains(RESOLUTION)) prefs.edit()
            .putString(RESOLUTION, FULL_HD)
            .putString("list_fps", "60")
            .putString("video_format", "neverh265")
            .putBoolean("checkbox_enable_hdr", false)
            .apply()
        if (prefs.getString(FRAME_PACING, null)?.let { it !in PACING_MODES } == true) prefs.edit().remove(FRAME_PACING).apply()
        return prefs
    }

    /** Turns [EXPERIMENTAL_1440P] [on] or off, and the size the stream reads with it. */
    fun set1440p(prefs: SharedPreferences, on: Boolean) =
        prefs.edit().putBoolean(EXPERIMENTAL_1440P, on).putString(RESOLUTION, if (on) QUAD_HD else FULL_HD).apply()
}
