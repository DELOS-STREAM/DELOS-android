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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.limelight.shell.FocusTracker
import com.limelight.shell.Layer
import com.limelight.shell.LocalFocusTracker
import com.limelight.shell.LocalShell
import com.limelight.shell.SceneMain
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
import com.limelight.xbox.CloudPlayed
import com.limelight.xbox.CloudRunning
import com.limelight.xbox.CloudTime
import com.limelight.xbox.XboxAccountState
import com.limelight.xbox.XboxConsole
import com.limelight.xbox.XboxConsoleGames
import com.limelight.xbox.XboxKept
import com.limelight.xbox.XboxLibrary
import com.limelight.xbox.XboxOffering
import com.limelight.xbox.XboxTarget
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

/** The cloud's covers never lose the focus: after every change of the list a press of the D-pad goes on from the game it was on. */
class XboxCloudFocusSceneTest {
    /** 160 games, every third of them in the plan, so the whole catalogue puts a game far below its place in the plan's list. */
    private object Games : XboxLibrary {
        private val games = (100 until 260).map { CloudGame("g$it", XboxTarget(XboxOffering.CLOUD, "T$it"), "Game $it", it % 3 == 0, categories = listOf(if (it % 3 == 0) "Mine" else "Others")) }
        val whole = CloudLibrary(CloudAccess.ALLOWED, games = games, checkedAt = 1)
        override val state = MutableStateFlow(whole)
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
        /** What the start card is told; nothing yet: it waits. */
        val answer = MutableStateFlow<CloudAnswer?>(null)
        override suspend fun wait(id: String): Int? = answer.filterNotNull().first { !it.asking }.wait
        override suspend fun running(): CloudRunning? = answer.filterNotNull().first().running
        override suspend fun endRunning() = true
        override suspend fun picturesSize() = 0L
        override suspend fun deletePictures() = Unit
    }

    private object NoSource : XboxSource {
        override val account = MutableStateFlow(XboxAccountState(signedIn = true))
        override val kept: MutableStateFlow<List<XboxKept>> = MutableStateFlow(emptyList())
        override val player = MutableStateFlow<XboxPlayer?>(null)
        override fun signIn() = Unit
        override fun cancelSignIn() = Unit
        override fun refresh(all: Boolean) = Unit
        override fun signOut(): () -> Unit = {}
        override fun add(console: XboxConsole) = Unit
        override fun remove(id: String): () -> Unit = {}
    }

    /** What the consoles answer. */
    private object Installed : XboxConsoleGames {
        override val state = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
        override fun look(consoles: Collection<String>) = Unit
    }

    /** The page is in front: what it collects goes on. */
    private object InFront : LifecycleOwner {
        override val lifecycle = object : Lifecycle() {
            override val currentState = State.RESUMED
            override fun addObserver(observer: LifecycleObserver) {
                for (event in listOf(Event.ON_CREATE, Event.ON_START, Event.ON_RESUME)) (observer as? LifecycleEventObserver)?.onStateChanged(InFront, event)
            }
            override fun removeObserver(observer: LifecycleObserver) = Unit
        }
    }

    private val shell = ShellState(Screen.XboxCloud)
    private val home = kotlin.io.path.createTempDirectory("xboxcloud").toFile()
    private val context = Context(home, home, ShellText("en"))
    private val state = XboxCloudState.of(context, Games, Configuration().locales[0])
    private val back = BackDispatcher()
    private val tracker = FocusTracker()
    private val menuRow = FocusRequester()
    private var menu by mutableStateOf(false)
    private var card by mutableStateOf<XboxCloudSheet?>(null)
    private var inCard = false
    private lateinit var focus: FocusManager
    private lateinit var scene: ImageComposeScene
    private var time = 0L

    @BeforeTest
    fun open() {
        SceneMain.open()
        XboxWorld.previewLibrary = Games
        XboxWorld.preview = NoSource
        state.zone = CloudZone.GRID
        state.focused = "g240"
        scene = ImageComposeScene(1920, 1080, Density(1f), SceneMain) {
            CompositionLocalProvider(
                LocalContext provides context, LocalDelosColors provides delosColors(Appearance(), null), LocalShell provides shell, LocalFocusTracker provides tracker, LocalBackDispatcher provides back,
                LocalLifecycleOwner provides InFront, LocalWindowInfo provides object : WindowInfo { override val isWindowFocused = true },
                LocalFeedback provides Feedback().apply { soundsEnabled = false }, LocalStage provides StageMetrics(dpPerPx = 1f), LocalReducedMotion provides true,
            ) {
                focus = LocalFocusManager.current
                XboxCloudScreen(Appearance())
                Box(Modifier.onFocusChanged { inCard = it.hasFocus }) { XboxCloudLayer(card) { card = null } }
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
        state.info = null
        state.search(null)
        state.filter { CloudFilter() }
        state.setColumns(XboxCloudLayout.kind(StageMetrics(dpPerPx = 1f)), 6)
        scene.close()
        SceneMain.close()
        Games.answer.value = null
        Games.state.value = Games.whole
        XboxWorld.previewLibrary = null
        XboxWorld.preview = null
        XboxWorld.previewGames = null
        NoSource.kept.value = emptyList()
        Installed.state.value = emptyMap()
        home.deleteRecursively()
    }

    private fun frames(count: Int = 30) = repeat(count) {
        time += 16
        SceneMain.run()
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

    /** Whatever the service answers, now or later, and whatever the card's button says then: it has the focus, and a press never reaches the page behind. */
    @Test
    fun `the start card keeps the focus through every verdict`() {
        val before = state.focused
        val game = state.page.games.first { it.id == before }
        fun held(what: String) {
            frames(12)
            assertEquals(true, inCard, "$what: the card has the focus")
            for (way in listOf(FocusDirection.Right, FocusDirection.Down, FocusDirection.Up, FocusDirection.Left)) focus.moveFocus(way)
            frames(4)
            assertEquals(true, inCard, "$what: the arrows stay in the card")
            assertEquals(before, state.focused, "$what: the page behind did not move")
        }
        val none = CloudRunning(null, 0)
        val answers = mapOf("offline" to CloudAnswer(null, null), "no wait" to CloudAnswer(none, 0), "a queue" to CloudAnswer(none, 40), "another device" to CloudAnswer(CloudRunning(null, 2), null))
        for ((what, answer) in answers) for (back in listOf(false, true)) {
            Games.answer.value = null
            card = XboxCloudSheet.Start(game, null)
            held("not answered yet")
            // The card's second button keeps it as well
            if (back) for (way in listOf(FocusDirection.Right, FocusDirection.Down)) focus.moveFocus(way)
            Games.answer.value = answer
            held(what)
            for (minutes in listOf(0, 90)) {
                Games.state.value = Games.whole.copy(time = CloudTime(minutes, 600))
                held("$what, then $minutes minutes left")
            }
            card = null
            frames()
            Games.state.value = Games.whole
        }
        card = XboxCloudSheet.Start(Games.whole.games.first { !it.playable }, null)
        held("outside the plan, without a genre")
    }

    /** What a stream brought waits while a game's info is open: its new order must not take the focus into the covers behind. */
    private fun consoles(vararg ids: String) {
        XboxWorld.previewGames = Installed
        NoSource.kept.value = ids.map { XboxKept(it, "Console $it", "XboxSeriesX") }
    }

    /** The cloud and the consoles answer in any order while the card is open: its rows change, the focus stays in it. */
    @Test
    fun `the rows for cloud and consoles keep the focus through every answer`() {
        consoles("a", "b")
        val before = state.focused
        card = XboxCloudSheet.Start(state.page.games.first { it.id == before }, null)
        fun held(what: String) {
            frames(12)
            assertEquals(true, inCard, "$what: the card has the focus")
            for (way in listOf(FocusDirection.Down, FocusDirection.Down, FocusDirection.Down, FocusDirection.Right, FocusDirection.Up, FocusDirection.Up, FocusDirection.Up, FocusDirection.Left)) { focus.moveFocus(way); frames(2) }
            assertEquals(true, inCard, "$what: the arrows stay in it")
            assertEquals(before, state.focused, "$what: the page behind did not move")
        }
        held("nothing is known")
        for (installed in listOf(mapOf("a" to emptySet()), mapOf("a" to emptySet(), "b" to setOf("G240")), emptyMap())) {
            Installed.state.value = installed
            held("$installed")
        }
        for (minutes in listOf(90, 0, 90, 0)) {
            // From the cloud's row, which closes when the hours are gone
            repeat(3) { focus.moveFocus(FocusDirection.Up); frames(2) }
            Games.state.value = Games.whole.copy(time = CloudTime(minutes, 600))
            held("$minutes minutes left")
        }
        Games.answer.value = CloudAnswer(null, null)
        held("offline")
    }

    @Test
    fun `the buttons for cloud and consoles keep the focus in the info`() {
        consoles("a")
        state.info = state.page.games.first { it.id == "g240" }
        frames(60)
        fun starts() = XboxCloudBar.hints.first().label
        val start = starts()
        Games.state.value = Games.whole.copy(time = CloudTime(0, 600))
        frames()
        assertEquals(start, starts(), "the console's button took the focus from the cloud's")
        assertEquals("g240", state.focused)
        Installed.state.value = mapOf("a" to emptySet())
        frames()
        check(starts() != start) { "it says now that it downloads" }
        assertEquals(true, shell.restoreScreenFocus?.invoke(), "after a card the info's open way takes the focus")
    }

    @Test
    fun `a list that waited stays out of an open info`() {
        val before = state.page.number
        state.info = state.page.games.first { it.id == "g240" }
        frames()
        Games.state.value = Games.whole.copy(recent = listOf(CloudPlayed("g150", 5)))
        frames()
        state.settle()
        frames()
        assertEquals(before, state.page.number, "nothing moves under the info")
        for (way in listOf(FocusDirection.Left, FocusDirection.Up)) focus.moveFocus(way)
        frames()
        assertEquals("g240", state.focused, "and no cover takes the focus")
        // A card over it gives the focus back to the info, not to the page
        assertEquals(true, shell.restoreScreenFocus?.invoke())
        frames()
        assertEquals("g240", state.focused)
        back.back()
        frames()
        assertEquals(null, state.info)
        right()
        check(state.focused != "g240") { "the covers have the focus again" }
    }

    @Test
    fun `the info of a search result opened from the options gives it back`() {
        state.search("Game 2")
        state.zone = CloudZone.GRID
        frames()
        val found = state.page.games
        menu = true
        frames(2)
        menuRow.requestFocus()
        tracker.focused(menuRow, null, null, false)
        menu = false
        state.focused = found[0].id
        state.info = found[0]
        frames()
        back.back()
        frames()
        assertEquals(found[1].id, right())
    }

    @Test
    fun `the filter keeps the focus when a choice or X takes its chip away`() {
        state.filter { it.copy(everything = true) }
        shell.openLayer(Layer.XboxCloud(XboxCloudSheet.Filter), tracker)
        card = XboxCloudSheet.Filter
        frames(60)
        assertEquals(true, inCard)
        // Down through all of it: X works from every chip, also from one that only the whole catalogue has, and from the button that rests then
        for (steps in 0..9) {
            repeat(steps) { focus.moveFocus(FocusDirection.Down); frames(2) }
            for (side in 0..1) {
                if (side == 1) { focus.moveFocus(FocusDirection.Right); frames(2) }
                XboxCloudBar.clearFilter(shell, Feedback().apply { soundsEnabled = false })
                frames(10)
                assertEquals(true, inCard, "$steps down, $side right")
                state.filter { it.copy(everything = true) }
                frames(10)
                assertEquals(true, inCard)
            }
        }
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
