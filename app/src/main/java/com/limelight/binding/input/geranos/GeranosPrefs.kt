package com.limelight.binding.input.geranos

import com.limelight.shell.platform.SharedPreferences

/** The stored choices of DELOS Geranos (Settings → Controls), kept like every other stream setting: per profile, or per game. */
object GeranosPrefs {
    /** The switch: DELOS Geranos instead of the free on-screen layout. */
    const val ENABLED = "checkbox_geranos"
    const val LAYOUT = "list_geranos_layout"
    const val MAIN = "list_geranos_main"
    const val CAMERA = "list_geranos_camera"
    const val SENSITIVITY = "seekbar_geranos_sensitivity"
    const val INVERT = "checkbox_geranos_invert"
    const val DEAD_ZONE = "seekbar_geranos_dead_zone"
    const val SIZE = "seekbar_geranos_size"
    const val OPACITY = "seekbar_geranos_opacity"
    const val OPACITY_DEFAULT = 75
    const val TOGGLES = "checkbox_geranos_toggle"
    const val HAPTICS = "checkbox_geranos_haptics"
    const val PINS = "list_geranos_pins"

    /** Every row of DELOS Geranos, for a platform that has not ported it. */
    val KEYS = listOf(ENABLED, LAYOUT, PINS, MAIN, CAMERA, SENSITIVITY, INVERT, DEAD_ZONE, SIZE, OPACITY, TOGGLES, HAPTICS)

    @JvmStatic
    fun read(prefs: SharedPreferences): GeranosSettings = GeranosSettings(
        kind = GeranosKind.entries.firstOrNull { it.name.lowercase() == prefs.getString(LAYOUT, null) } ?: GeranosKind.CLEAN,
        camera = if (prefs.getString(CAMERA, null) == "mouse") GeranosCamera.MOUSE else GeranosCamera.STICK,
        main = when (prefs.getString(MAIN, null)) { "x" -> GeranosButton.X; "rt" -> GeranosButton.RT; else -> GeranosButton.A },
        pins = when (prefs.getString(PINS, null)) {
            "shoulders" -> setOf(GeranosPin.LB, GeranosPin.RB)
            "dpad" -> setOf(GeranosPin.DPAD)
            "both" -> setOf(GeranosPin.LB, GeranosPin.RB, GeranosPin.DPAD)
            else -> emptySet()
        },
        sensitivity = prefs.getInt(SENSITIVITY, 100).coerceIn(40, 250) / 100f,
        invert = prefs.getBoolean(INVERT, false),
        size = prefs.getInt(SIZE, 100).coerceIn(80, 130) / 100f,
        floor = prefs.getInt(DEAD_ZONE, 25).coerceIn(0, 40) / 100f,
        toggles = prefs.getBoolean(TOGGLES, true),
    )

    /**
     * Whether a settings row shows while DELOS Geranos is on or off (owner, 2026-12-22): on, everything of the free layout is hidden and its own
     * rows show; off, only its switch. What only one layout uses shows with that layout.
     */
    fun shows(key: String, values: Map<String, *>): Boolean {
        val on = values[ENABLED] == true
        val layout = values[LAYOUT] ?: "clean"
        return when (key) {
            in FREE_LAYOUT -> !on
            LAYOUT, SIZE, OPACITY, HAPTICS -> on
            MAIN, CAMERA, SENSITIVITY, INVERT, TOGGLES -> on && layout != "gamepad"
            DEAD_ZONE -> on && layout != "gamepad" && values[CAMERA] != "mouse"
            PINS -> on && layout == "clean"
            else -> true
        }
    }

    /** The rows of the free on-screen layout. */
    private val FREE_LAYOUT = setOf(
        "checkbox_show_onscreen_controls", "seekbar_osc_opacity", "checkbox_vibrate_osc", "checkbox_hide_osc_when_has_gamepad", "checkbox_only_show_L3R3", "checkbox_show_guide_button",
        "checkbox_enable_analog_stick_new", "seekbar_osc_free_analog_stick_opacity", "option_reset_osc_preference",
    )
}
