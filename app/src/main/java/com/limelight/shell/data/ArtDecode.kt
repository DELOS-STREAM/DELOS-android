package com.limelight.shell.data

import android.os.Process
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import java.util.concurrent.Executors

/**
 * Where artwork is decoded, blurred and analysed: at most half the cores, at background priority. Before, every cover entering
 * the row and every focused game's background decoded on its own IO or Default thread at normal priority, so a focus move on a
 * four-core TV ran four PNG decodes against the main and render threads and the interface dropped frames (docs/gui/PERFORMANCE.md).
 * Network transfers stay on Dispatchers.IO.
 */
object ArtDecode {
    private val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1)

    val dispatcher: CoroutineDispatcher = Executors.newFixedThreadPool(threads) { task ->
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            task.run()
        }, "delos-art").apply { isDaemon = true }
    }.asCoroutineDispatcher()
}
