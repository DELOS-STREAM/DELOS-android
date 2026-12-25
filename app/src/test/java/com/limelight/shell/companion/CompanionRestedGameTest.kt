package com.limelight.shell.companion

import android.app.Application
import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import com.limelight.shell.data.Playtime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The companion turns to a game only once the focus rests on it (issue #329: the page's turn took the frames of the library's moving row). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class CompanionRestedGameTest {
    private var focused by mutableStateOf(game("a"))
    private val shown = mutableListOf<String>()
    private val clock = BroadcastFrameClock()

    private fun game(key: String, name: String = key) = CompanionGame(
        key, name, running = false, otherRunning = null, logo = null, year = null, studio = null, rating = null, summary = null,
        genres = emptyList(), completionSeconds = null, hdr = null, playtime = Playtime.NONE, onAction = {},
    )

    /** What was written reaches the composition with the next frame. */
    private suspend fun frame() = repeat(2) {
        Snapshot.sendApplyNotifications()
        yield()
        clock.sendFrame(0)
        yield()
    }

    private suspend fun focus(game: CompanionGame) { focused = game; frame() }

    @Test fun aGameThatIsOnlyPassedIsNeverShown() = runBlocking {
        val recomposer = Recomposer(coroutineContext + clock)
        val running = launch(clock) { recomposer.runRecomposeAndApplyChanges() }
        val composition = Composition(NoNodes, recomposer)
        composition.setContent { restedGame(focused).name.let { name -> SideEffect { if (shown.lastOrNull() != name) shown += name } } }
        frame()
        assertEquals("the first game shows at once", listOf("a"), shown)
        focus(game("b"))
        focus(game("c"))
        focus(game("c", "c with its details"))
        assertEquals("neither passed nor not yet rested on", listOf("a"), shown)
        withTimeout(10_000) { while (shown.last() == "a") { delay(20); frame() } }
        assertEquals(listOf("a", "c with its details"), shown)
        focus(game("c", "c running"))
        assertEquals("news of the shown game do not wait", "c running", shown.last())
        composition.dispose()
        recomposer.close()
        running.join()
    }

    private object NoNodes : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = Unit
        override fun insertBottomUp(index: Int, instance: Unit) = Unit
        override fun remove(index: Int, count: Int) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun onClear() = Unit
    }
}
