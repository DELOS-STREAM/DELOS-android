package com.limelight.ps.remote

import com.limelight.ps.PsException
import com.limelight.ps.PsLog
import com.limelight.shell.platform.Context

/**
 * The entry point of internet play for PsConnection: whether it can be tried (a PSN sign-in with tokens), and opening a session
 * with a paired console through PSN (docs/research/ps-remote-play-internet.md).
 */
object PsRemotePlay {
    private const val TAG = "PsRemote"

    /** Whether the PSN sign-in of internet play was made (signing in again while pairing makes it). */
    fun available(context: Context): Boolean = PsnTokenStore.get(context).tokens != null

    /**
     * Opens a session with the paired console [consoleId], named [names] (DELOS name, console nickname) for finding it among the
     * account's consoles. Blocking; throws [PsException] or [PsnSignInNeeded].
     */
    fun open(context: Context, consoleId: String, names: List<String>, progress: (PsRemoteStep) -> Unit = {}): PsRemoteSession {
        progress(PsRemoteStep.SIGN_IN)
        val store = PsnTokenStore.get(context)
        val tokens = store.validTokens() ?: throw PsnSignInNeeded("no PSN sign-in for internet play")
        val api = PsnApi(tokens.access)
        progress(PsRemoteStep.FIND)
        val duid = store.consoleDuid(consoleId) ?: run {
            val consoles = api.consoles()
            val found = PsRemoteSession.match(consoles, names)
                ?: throw PsException("PSN: no console with Remote Play on matches (${consoles.size} listed)")
            store.setConsoleDuid(consoleId, found.duid)
            found.duid
        }
        PsLog.i(TAG, "opening an internet session")
        return PsRemoteSession.open(tokens.access, duid, api, progress)
    }
}
