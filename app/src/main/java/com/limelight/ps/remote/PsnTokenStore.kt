package com.limelight.ps.remote

import com.limelight.shell.platform.Context

/**
 * Where internet play keeps its PSN tokens and which PSN console (duid) each paired console is, in the app's private preferences
 * like the consoles' registration keys (PsConsoleStore). The tokens are credentials.
 */
class PsnTokenStore private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("ps_psn", Context.MODE_PRIVATE)

    var tokens: PsnTokens?
        @Synchronized get() {
            val access = prefs.getString(ACCESS, null) ?: return null
            val refresh = prefs.getString(REFRESH, null) ?: return null
            val duid = prefs.getString(DUID, null) ?: return null
            return PsnTokens(access, refresh, prefs.getLong(EXPIRES, 0L), duid)
        }
        @Synchronized set(value) {
            val e = prefs.edit()
            if (value == null) e.remove(ACCESS).remove(REFRESH).remove(EXPIRES).remove(DUID)
            else e.putString(ACCESS, value.access).putString(REFRESH, value.refresh).putLong(EXPIRES, value.expiresAtMs).putString(DUID, value.duid)
            e.apply()
        }

    /** A fresh access token, refreshed first when it is near its end (9.2 step 5); null without a sign-in. */
    @Synchronized
    fun validTokens(): PsnTokens? {
        val t = tokens ?: return null
        if (t.fresh()) return t
        return try { PsnAuth.refresh(t).also { tokens = it } }
        catch (e: PsnSignInNeeded) { tokens = null; throw e }
    }

    /** The PSN duid of the paired console [consoleId], once matched. */
    fun consoleDuid(consoleId: String): String? = prefs.getString("$CONSOLE$consoleId", null)

    fun setConsoleDuid(consoleId: String, duid: String) = prefs.edit().putString("$CONSOLE$consoleId", duid).apply()

    companion object {
        private const val ACCESS = "access"
        private const val REFRESH = "refresh"
        private const val EXPIRES = "expires"
        private const val DUID = "duid"
        private const val CONSOLE = "console/"

        @Volatile private var instance: PsnTokenStore? = null
        fun get(context: Context): PsnTokenStore = instance ?: synchronized(this) { instance ?: PsnTokenStore(context).also { instance = it } }
    }
}
