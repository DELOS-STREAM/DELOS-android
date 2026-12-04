package com.limelight.shell.settings

import com.limelight.shell.platform.Context
import com.limelight.shell.platform.Intent
import com.limelight.utils.ExternalDisplayControlActivity

/*
 * The launch snapshot of a game's settings for DELOS for Linux: Android's Bundle is a HashMap here, carried in the stream
 * request (Intent) under GameSettingsStore.EXTRA for DELOS for Linux's stream.
 */

/** Capture the effective values for this launch, including inherited values. Never activate a profile. */
fun GameSettingsStore.snapshot(): HashMap<String, Any> = HashMap<String, Any>().apply {
    launchValues().forEach { (key, value) ->
        when (value) {
            is String, is Boolean, is Int, is Float -> put(key, value)
        }
    }
}

/** External-display launches wrap the actual stream request; attach the snapshot to that inner intent. */
fun GameSettingsStore.Companion.attach(intent: Intent, snapshot: HashMap<String, Any>) {
    val nested = intent.getIntentExtra(ExternalDisplayControlActivity.EXTRA_LAUNCH_INTENT)
    if (nested != null) {
        attach(nested, snapshot)
        intent.putExtra(ExternalDisplayControlActivity.EXTRA_LAUNCH_INTENT, nested)
    } else intent.putExtra(GameSettingsStore.EXTRA, HashMap(snapshot))
}

/**
 * The launch snapshot [context] sees, as a lookup by key; null when it has none. Only Android's stream Activity sees its
 * launch snapshot; the shell's context on DELOS for Linux is never that, so the profile's values apply.
 */
@Suppress("UNUSED_PARAMETER")
internal fun launchSnapshot(context: Context): ((String) -> Any?)? = null

/**
 * The store of the game a stream Activity was launched for. DELOS for Linux never creates Android's stream Activity
 * (com.limelight.DelosStreamActivity is only its extra names here), so there is none.
 */
@Suppress("UNUSED_PARAMETER")
fun GameSettingsStore.Companion.forLaunch(game: com.limelight.DelosStreamActivity): GameSettingsStore? = null
