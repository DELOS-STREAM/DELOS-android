package com.limelight.ps.remote

import com.limelight.R
import com.limelight.ps.PsCodec
import com.limelight.ps.PsCtrl
import com.limelight.ps.PsLog
import com.limelight.ps.PsRoute
import com.limelight.ps.PsRoutes
import com.limelight.ps.PsTarget
import com.limelight.shell.platform.Context
import com.limelight.shell.ps.PsConsole
import java.net.DatagramSocket
import java.net.InetAddress

/**
 * Internet play as a [PsRoute] (docs/research/ps-remote-play-internet.md): the PSN session, the holes and the registration are made
 * when it opens; ctrl, the data hole and the switch follow PsConnection's steps. Each step shows its numbered loader line, and a
 * failure names the step it stopped at.
 */
class PsInternetRoute private constructor(private val context: Context, private val stage: (String) -> Unit) : PsRoute {
    private lateinit var session: PsRemoteSession
    private lateinit var console: PsConsole
    /** The loader line of the step running now. */
    @Volatile private var step: String? = null
    private var logged = 0

    override val address: InetAddress get() = session.consoleAddress.address
    override val target: PsTarget get() = session.registered.target
    override val ctrlTries: Int get() = 1
    override val lateSessionId: Boolean get() = true

    private fun progress(s: PsRemoteStep) {
        val text = context.getString(s.text, s.ordinal + 1, PsRemoteStep.entries.size)
        step = text
        PsLog.i(TAG, "internet step: $s")
        stage(text)
    }

    override fun open() { session = PsRemotePlay.open(context, console.id, listOfNotNull(console.name, console.console.nickname), ::progress) }

    override fun ctrl(codec: PsCodec): PsCtrl { progress(PsRemoteStep.CTRL); return session.ctrl(codec) }
    override fun ctrlFailed() = Unit

    override fun onCtrlMessage(type: Int, payload: ByteArray) {
        if (logged++ < LOG_LINES) PsLog.i(TAG, "internet ctrl message 0x%04x, %d bytes".format(type, payload.size))
        if (type == PsCtrl.LOGIN) PsLog.i(TAG, "internet login result ${payload.firstOrNull()?.let { it.toInt() and 0xFF }}")
        session.onCtrlMessage(type)
    }

    override fun openData(): DatagramSocket { progress(PsRemoteStep.DATA_HOLE); return session.openData() }
    override fun beforeStream() { progress(PsRemoteStep.SWITCH); session.switchToStream() }
    override fun failedStage(e: Exception): String? =
        step?.let { context.getString(R.string.ps_remote_failed, it, e.message ?: e.javaClass.simpleName) }
    override fun close() = session.close()

    companion object {
        private const val TAG = "PsRemote"
        private const val LOG_LINES = 20

        /** Makes internet play PsConnection's route when the console is not on this network (call once at start). */
        fun register() { PsRoutes.internet = ::open }

        /** The route to [c], opened by [PsRoute.open]; null without a PSN sign-in for internet play ([notice] says how to make one). */
        fun open(context: Context, c: PsConsole, stage: (String) -> Unit, notice: (String) -> Unit): PsRoute? {
            if (!PsRemotePlay.available(context)) { notice(context.getString(R.string.ps_remote_not_signed_in, c.name)); return null }
            return PsInternetRoute(context, stage).also { it.console = c }
        }
    }
}
