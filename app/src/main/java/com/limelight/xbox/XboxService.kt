package com.limelight.xbox

import com.limelight.diag.DiagLog
import com.limelight.shell.platform.Context
import com.limelight.shell.platform.Log

/** The signed-in account's parts that the interface and a stream share: one owner of the tokens, or two would renew them against each other. */
internal class XboxService private constructor(context: Context) {
    val log = XboxLog { Log.i(TAG, it); DiagLog.i(TAG, it) }
    val http: XboxHttp = OkXboxHttp()
    val store = XboxTokenStore(context, log)
    val profiles = XboxProfiles(http, OkXboxPictures, log)
    val profileStore = XboxProfileCache(context, log)

    /** Opens the Keystore the first time: off the main thread. */
    val tokens by lazy { XboxTokens(http, SystemXboxClock, store, log) }

    companion object {
        const val TAG = "XBOX" // l10n-ignore
        private var instance: XboxService? = null

        @Synchronized
        fun get(context: Context): XboxService = instance ?: XboxService(context.applicationContext).also { instance = it }
    }
}
