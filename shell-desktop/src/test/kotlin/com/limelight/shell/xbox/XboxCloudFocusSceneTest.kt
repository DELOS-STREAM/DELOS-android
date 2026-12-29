package com.limelight.shell.xbox

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.limelight.shell.FocusTracker
import com.limelight.shell.LocalFocusTracker
import com.limelight.shell.LocalShell
import com.limelight.shell.Screen
import com.limelight.shell.ShellState
import com.limelight.shell.platform.BackDispatcher
import com.limelight.shell.platform.Configuration
import com.limelight.shell.platform.Context
import com.limelight.shell.platform.LocalBackDispatcher
import com.limelight.shell.platform.LocalContext
import com.limelight.shell.platform.ShellText
import com.limelight.shell.settings.Appearance
import com.limelight.shell.ui.Feedback
import com.limelight.shell.ui.LocalDelosColors
import com.limelight.shell.ui.LocalFeedback
import com.limelight.shell.ui.LocalReducedMotion
import com.limelight.shell.ui.LocalStage
import com.limelight.shell.ui.StageMetrics
import com.limelight.shell.ui.delosColors
import com.limelight.xbox.CloudAccess
import com.limelight.xbox.CloudDetails
import com.limelight.xbox.CloudFacts
import com.limelight.xbox.CloudGame
import com.limelight.xbox.CloudLibrary
import com.limelight.xbox.CloudPicture
import com.limelight.xbox.CloudPlayTime
import com.limelight.xbox.CloudRunning
import com.limelight.xbox.XboxAccountState
import com.limelight.xbox.XboxConsole
import com.limelight.xbox.XboxKept
import com.limelight.xbox.XboxLibrary
import com.limelight.xbox.XboxOffering
import com.limelight.xbox.XboxTarget
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.coroutines.CoroutineContext
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The cloud's covers never lose the focus: after every change of the list a press of the D-pad goes on from the game it was on. */
class XboxCloudFocusSceneTest {
    /** 160 games, every third of them in the plan, so the whole catalogue puts a game far below its place in the plan's list. */
    private object Games : XboxLibrary {
        private val games = (100 until 260).map { CloudGame("g$it", XboxTarget(XboxOffering.CLOUD, "T$it"), "Game $it", it % 3 == 0) }
        override val state = MutableStateFlow(CloudLibrary(CloudAccess.ALLOWED, games = games, checkedAt = 1))
        override val playedChanges = MutableStateFlow(0)
        override fun shown() = Unit
        override fun glance() = Unit
        override fun refresh() = Unit
        override fun visible(ids: List<String>) = Unit
        override fun kept(address: String, kind: CloudPicture) = null
        override suspend fun picture(address: String, kind: CloudPicture) = null
        override suspend fun details(id: String): CloudDetails? = null
        override suspend fun facts(id: String): CloudFacts? = null
        override fun played(id: String): CloudPlayTime? = null
        override suspend fun wait(id: String): Int? = null
        override suspend fun running(): CloudRunning? = null
        override suspend fun endRunning() = true
        override suspend fun picturesSize() = 0L
        override suspend fun deletePictures() = Unit
    }

    private object NoSource : XboxSource {
        override val account = MutableStateFlow(XboxAccountState(signedIn = true))
        override val kept = MutableStateFlow(emptyList<XboxKept>())
        override val player = MutableStateFlow<XboxPlayer?>(null)
        override fun signIn() = Unit
        override fun cancelSignIn() = Unit
        override fun refresh(all: Boolean) = Unit
        override fun signOut(): () -> Unit = {}
        override fun add(console: XboxConsole) = Unit
        override fun remove(id: String): () -> Unit = {}
    }

    private object NoLifecycle : LifecycleOwner {
        override val lifecycle = object : Lifecycle() {
            override val currentState = State.DESTROYED
            override fun addObserver(observer: LifecycleObserver) = Unit
            override fun removeObserver(observer: LifecycleObserver) = Unit
        }
    }

    /** What the page starts runs between the frames, as on a main thread; a delay ends in real time. */
    private object Between : CoroutineDispatcher() {
        private val waiting = ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { waiting += block }
        fun run() { while (true) (waiting.poll() ?: return).run() }
        fun clear() = waiting.clear()
    }

    private val shell = ShellState(Screen.XboxCloud)
    private val home = kotlin.io.path.createTempDirectory("xboxcloud").toFile()
    private val context = Context(home, home, ShellText("en"))
    private val state = XboxCloudState.of(context, Games, Configuration().locales[0])
    private val back = BackDispatcher()
    private val tracker = FocusTracker()
    private val menuRow = FocusRequester()
    private var menu by mutableStateOf(false)
    private lateinit var focus: FocusManager
    private lateinit var scene: ImageComposeScene
    private var time = 0L

    @BeforeTest
    fun open() {
        XboxWorld.previewLibrary = Games
        XboxWorld.preview = NoSource
        state.zone = CloudZone.GRID
        state.focused = "g240"
        scene = ImageComposeScene(1920, 1080, Density(1f), Between) {
            CompositionLocalProvider(
                LocalContext provides context, LocalDelosColors provides delosColors(Appearance(), null), LocalShell provides shell, LocalFocusTracker provides tracker, LocalBackDispatcher provides back,
                LocalLifecycleOwner provides NoLifecycle, LocalWindowInfo provides object : WindowInfo { override val isWindowFocused = true },
                LocalFeedback provides Feedback().apply { soundsEnabled = false }, LocalStage provides StageMetrics(dpPerPx = 1f), LocalReducedMotion provides true,
            ) {
                focus = LocalFocusManager.current
                XboxCloudScreen(Appearance())
                if (menu) Box(Modifier.size(10.dp).focusRequester(menuRow).focusable())
            }
        }
        frames(40)
        assertEquals("g243", right())
        focus.moveFocus(FocusDirection.Left)
        frames()
    }

    @AfterTest
    fun close() {
        state.filter { CloudFilter() }
        state.setColumns(XboxCloudLayout.kind(StageMetrics(dpPerPx = 1f)), 6)
        scene.close()
        Between.clear()
        XboxWorld.previewLibrary = null
        XboxWorld.preview = null
        home.deleteRecursively()
    }

    private fun frames(count: Int = 30) = repeat(count) {
        time += 16
        Between.run()
        scene.render(time * 1_000_000)
        // Delays run in real time, beside the frames
        Thread.sleep(8)
    }

    /** The game right of the focus; the page's own memory of the focus does not move without one. */
    private fun right(): String? {
        focus.moveFocus(FocusDirection.Right)
        frames()
        return state.focused
    }

    @Test
    fun `a longer list keeps the focus on its game`() {
        state.filter { it.copy(everything = true) }
        frames()
        assertEquals("g241", right())
    }

    @Test
    fun `another number of covers a row keeps it too`() {
        for (step in listOf(1, 1, -1)) {
            shell.onTrigger!!(step)
            frames()
        }
        assertEquals("g243", right())
    }

    @Test
    fun `the info opened from the options gives it back`() {
        menu = true
        frames(2)
        menuRow.requestFocus()
        tracker.focused(menuRow, null, null, false)
        menu = false
        state.info = state.page.games.first { it.id == state.focused }
        frames()
        back.back()
        frames()
        assertEquals(null, state.info)
        assertEquals("g243", right())
    }

    @Test
    fun `the tabs next to an empty one and back to it keep it`() {
        val before = state.page.number
        state.filter { it.copy(genres = setOf("none")) }
        frames()
        check(state.page.number != before && state.page.games.isEmpty())
        // The message's button has the focus and brings the games back
        state.filter { it.copy(genres = emptySet()) }
        frames()
        assertEquals(state.page.games[1].id, right())
    }
}
