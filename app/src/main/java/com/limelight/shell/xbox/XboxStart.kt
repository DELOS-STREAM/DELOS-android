package com.limelight.shell.xbox

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.limelight.R
import com.limelight.shell.ContextMenu
import com.limelight.shell.LocalShell
import com.limelight.shell.MenuItem
import com.limelight.shell.Screen
import com.limelight.shell.ShellState
import com.limelight.shell.ToastAction
import com.limelight.shell.platform.stringResource
import com.limelight.shell.screens.SettingsLayout
import com.limelight.shell.screens.StartColumn
import com.limelight.shell.screens.StartFit
import com.limelight.shell.screens.StartFocus
import com.limelight.shell.screens.StartHeading
import com.limelight.shell.screens.StartItem
import com.limelight.shell.screens.StartPill
import com.limelight.shell.screens.StartSide
import com.limelight.shell.screens.startNotice
import com.limelight.shell.side.PlatformSide
import com.limelight.shell.side.ShellSide
import com.limelight.shell.ui.*
import com.limelight.utils.ToastKind
import com.limelight.xbox.XboxAccountState
import com.limelight.xbox.XboxEntry
import com.limelight.xbox.XboxFailure
import com.limelight.xbox.XboxStartContent
import com.limelight.xbox.XboxStartContent.Phase
import com.limelight.xbox.XboxStatus
import com.limelight.xbox.XboxWarning

/** What the XBOX side of the start screen shows now: its [content], the account behind it and the [side]'s texts for the shared column. */
internal class XboxStart(val source: XboxSource, val content: XboxStartContent, val account: XboxAccountState, val player: XboxPlayer?, val side: StartSide) {
    /** The Game Pass card stands under the consoles; else the side has today's column of the other two. */
    val card: Boolean get() = content.cloud && content.phase != Phase.SETUP

    /** Its texts are measured with the other sides' ([StartColumn]), so that all stand level: only while it has the same column. */
    val sharesColumn: Boolean get() = !card && content.phase != Phase.SETUP
}

/** The start screen's XBOX side as it is now. */
@Composable
internal fun rememberXboxStart(): XboxStart {
    val source = rememberXbox()
    val account by source.account.collectAsStateWithLifecycle()
    val kept by source.kept.collectAsStateWithLifecycle()
    val player by source.player.collectAsStateWithLifecycle()
    val content = remember(account, kept) { XboxStartContent.of(account, kept, XBOX_CLOUD_SUPPORTED) }
    val cloud = content.cloud
    val sub = stringResource(when (content.phase) {
        Phase.SETUP -> R.string.xbox_start_setup_note
        Phase.LOADING -> if (cloud) R.string.xbox_start_loading else R.string.xbox_start_loading_consoles
        Phase.READY -> if (content.consoles.isEmpty()) { if (cloud) R.string.xbox_start_add_cloud else R.string.xbox_start_add }
            else if (cloud) R.string.xbox_start_choose_cloud else R.string.xbox_start_choose
    })
    val items = content.consoles.map { StartItem(it.name, it.model, status = consoleStatus(it, account)) } +
        StartItem(stringResource(R.string.xbox_add_console), stringResource(R.string.xbox_add_meta))
    return XboxStart(source, content, account, player, StartSide(sub, items, stringResource(R.string.xbox_settings_title), startNotice(PlatformSide.XBOX)))
}

/** A console's line: what the service warns about first (it changes how a stream will be), else its state. */
@Composable
internal fun consoleStatus(console: XboxEntry, account: XboxAccountState): CircleStatus {
    val warn = StatusColors.warnText(LocalDelosColors.current.dark)
    val playable = console.status == XboxStatus.ON || console.status == XboxStatus.ASLEEP
    if (playable && XboxWarning.AWAY in console.warnings) return CircleStatus(stringResource(R.string.xbox_warning_away), Symbols.HOME, color = warn)
    if (playable && XboxWarning.WIRELESS in console.warnings) return CircleStatus(stringResource(R.string.xbox_warning_wifi), Symbols.WIFI, color = warn)
    return when (console.status) {
        XboxStatus.ON -> CircleStatus(stringResource(R.string.xbox_status_on), dot = OnlineGreen)
        XboxStatus.ASLEEP -> CircleStatus(stringResource(R.string.xbox_status_asleep), Symbols.DARK_MODE, filled = true)
        XboxStatus.OFF -> CircleStatus(stringResource(R.string.xbox_status_off), Symbols.POWER_SETTINGS_NEW)
        XboxStatus.UNREACHABLE -> CircleStatus(stringResource(R.string.xbox_status_unreachable), Symbols.WIFI_OFF)
        XboxStatus.UNKNOWN -> when {
            account.failure == XboxFailure.SIGNED_OUT -> CircleStatus(stringResource(R.string.xbox_status_signed_out), Symbols.WARNING, color = warn)
            account.loading || account.failure == null -> CircleStatus(stringResource(R.string.xbox_status_checking))
            else -> CircleStatus(stringResource(R.string.xbox_status_unknown))
        }
    }
}

/** How strong a console's glyph is: one that sleeps or is off differs from one that is on. */
internal fun glyphAlpha(status: XboxStatus): Float = when (status) {
    XboxStatus.ASLEEP -> .78f
    XboxStatus.OFF, XboxStatus.UNREACHABLE -> .5f
    else -> 1f
}

/** The player asked for a new list ([refreshXbox]); the start screen says when it is there ([XboxRefreshed]). Main thread. */
private var refreshAsked by mutableStateOf(false)

internal fun refreshXbox(source: XboxSource) {
    refreshAsked = true
    source.refresh()
}

/** Says once that the list the player asked for is there; a failure shows on the consoles themselves. */
@Composable
private fun XboxRefreshed(source: XboxSource) {
    val shell = LocalShell.current
    val res = textResources()
    LaunchedEffect(refreshAsked) {
        if (!refreshAsked) return@LaunchedEffect
        // The request starts off the main thread
        withTimeoutOrNull(REFRESH_START_MS) { source.account.first { it.loading } }
        val done = source.account.first { !it.loading }
        refreshAsked = false
        if (done.failure == null && done.signedIn == true) shell.showToast(res.getString(R.string.xbox_refreshed), Symbols.CHECK_CIRCLE, kind = ToastKind.SUCCESS)
    }
}

private const val REFRESH_START_MS = 500L

/** Signs out, says so and offers to take it back. */
internal fun signOutOfXbox(source: XboxSource, shell: ShellState, res: com.limelight.shell.platform.ShellText) {
    val undo = source.signOut()
    StartFocus.xbox = null
    shell.showToast(res.getString(R.string.xbox_signed_out), Symbols.LOGOUT, ToastAction(res.getString(R.string.profile_undo), undo))
}

/**
 * The XBOX side of the start screen under [title]. With an account and the cloud: the consoles, the Game Pass card and the settings
 * ([XboxCardColumn]); without the cloud the column of the PC and PlayStation sides ([sides]: the texts of all that share it); without an
 * account the ways to sign in ([XboxSetupColumn]).
 */
@Composable
internal fun XboxStartContent(title: String, start: XboxStart, sides: List<StartSide>, requestFocus: Boolean) {
    val shell = LocalShell.current
    val res = textResources()
    val content = start.content
    XboxRefreshed(start.source)
    val first = remember { FocusRequester() }
    val loading = content.phase == Phase.LOADING
    val setup = content.phase == Phase.SETUP
    fun known(key: String) = when (key) {
        StartFocus.SETTINGS -> true
        StartFocus.CARD -> start.card && !loading
        StartFocus.ADD -> !setup && !loading
        StartFocus.ENTRY, StartFocus.ENTRY_CLOUD -> setup
        else -> content.consoles.any { it.id == key }
    }
    // The first element, or back where the player was
    val focusKey = StartFocus.xbox?.takeIf(::known) ?: when {
        loading -> StartFocus.SETTINGS
        setup -> StartFocus.ENTRY
        else -> content.consoles.firstOrNull()?.id ?: StartFocus.ADD
    }
    if (requestFocus) {
        InitialFocus(first, content.phase to focusKey)
        RestoresScreenFocus(first)
    }
    var focused by remember { mutableStateOf<String?>(null) }
    // While the list loads the focus waits on the settings, which is no choice of the player's
    val waiting by rememberUpdatedState(loading)
    DisposableEffect(Unit) { onDispose { if (!waiting) focused?.let { StartFocus.xbox = it } } }
    fun onFocus(key: String) {
        focused = key
        shell.startFocus = if (key == StartFocus.ADD) StartFocus.XBOX_ADD else key
        if (!loading) StartFocus.xbox = key
    }
    val active = ShellSide.active.collectAsStateWithLifecycle().value == PlatformSide.XBOX
    com.limelight.shell.companion.PublishCompanionXbox(start, focused.takeIf { active })
    fun target(key: String): Modifier = if (key == focusKey) Modifier.focusRequester(first) else Modifier

    val circles: @Composable (Float, Float?, Float?, Boolean) -> Unit = { scale, item, gap, beside ->
        Circles(beside = (scale * CircleRowLayout.BIG_CIRCLE).takeIf { beside }, gap = gap) {
            if (loading) repeat(2) { GhostCircle(scale * CircleRowLayout.BIG_CIRCLE, item, beside) }
            else {
                content.consoles.forEachIndexed { i, console -> key(console.id) {
                    val texts = start.side.items[i]
                    CircleItem(
                        Symbols.CONSOLE_XBOX, texts.label, { XboxHandOver.play(shell, console, start.account) }, target(console.id), meta = texts.meta,
                        big = true, selected = i == 0, width = item, scale = scale, beside = beside, status = texts.status, iconAlpha = glyphAlpha(console.status),
                        contextMenu = consoleMenu(console, start.source, shell, res), onFocused = { onFocus(console.id) },
                    )
                } }
                val add = start.side.items.last()
                CircleItem(Symbols.ADD_DEVICE, add.label, { shell.navigate(Screen.Xbox(XboxStep.Consoles, back = Screen.Start)) }, target(StartFocus.ADD),
                    meta = add.meta, big = true, width = item, scale = scale, beside = beside, onFocused = { onFocus(StartFocus.ADD) })
            }
        }
    }
    val settings: @Composable () -> Unit = {
        PillButton(start.side.pill, Symbols.SETTINGS, { shell.navigate(Screen.XboxSettings()) },
            Modifier.popEntrance().then(target(StartFocus.SETTINGS)).onFocusChanged { if (it.isFocused) onFocus(StartFocus.SETTINGS) })
    }
    when {
        setup -> XboxSetupColumn(title, start.side, content.cloud, ::target, ::onFocus, settings) { want ->
            shell.navigate(Screen.Xbox(XboxStep.Notice(want), back = Screen.Start))
        }
        start.card -> XboxCardColumn(title, start, focused, circles, settings) { room ->
            GamePassCard(start.player.takeUnless { loading }, room, Modifier.staggerEntrance(), first.takeIf { focusKey == StartFocus.CARD },
                { onFocus(StartFocus.CARD) }) { XboxHandOver.openLibrary(shell) }
        }
        else -> StartColumn(title, sides, heading = { plan -> StartHeading(title, start.side.sub, statusRoom = plan.fit.statusRoom) },
            circles = { plan -> circles(plan.scale ?: LocalStage.current.compactScale, plan.item, null, plan.fit.beside) },
            pill = { plan -> StartPill(start.side.notice, plan, settings) })
    }
}

/** A console's options: a new list, and off the start screen (taken back from the toast). */
private fun consoleMenu(console: XboxEntry, source: XboxSource, shell: ShellState, res: com.limelight.shell.platform.ShellText) = ContextMenu(console.name, below = true, items = listOf(
    MenuItem(Symbols.REFRESH, res.getString(R.string.xbox_menu_refresh)) { refreshXbox(source) },
    MenuItem(Symbols.CLOSE, res.getString(R.string.xbox_menu_remove), danger = true) {
        val undo = source.remove(console.id)
        StartFocus.xbox = null
        shell.showToast(res.getString(R.string.xbox_removed, console.name), Symbols.CHECK_CIRCLE, ToastAction(res.getString(R.string.profile_undo), undo))
    },
))

/** A circle's place while the list is on its way: its bone, breathing with the card's. No focus. */
@Composable
internal fun GhostCircle(side: Float, item: Float?, beside: Boolean) {
    val colors = LocalDelosColors.current
    val breath: State<Float>? = if (LocalAmbientMotion.current)
        rememberEffectLoop(.55f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(2_600, easing = Motion.EaseInOut), androidx.compose.animation.core.RepeatMode.Reverse)) else null
    val circle: @Composable () -> Unit = {
        Box(Modifier.size(side.px).clip(CircleShape).background(colors.surface2).border(1.px, colors.line, CircleShape), contentAlignment = Alignment.Center) {
            val ink = colors.text.copy(alpha = .3f)
            Symbol(Symbols.CONSOLE_XBOX, (side * 96f / 220f).tpx, { ink.copy(alpha = ink.alpha * (breath?.value ?: 1f)) }, filled = false)
        }
    }
    if (beside) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(CircleRowLayout.labelGap(side).px)) {
        circle()
        Spacer(Modifier.size(180.px, 1.px))
    } else Column(Modifier.width((item ?: CircleRowLayout.ITEM_WIDTH).px), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(CircleRowLayout.labelGap(side).px)) {
        circle()
        // As tall as a circle's name and its two lines, so nothing moves when they come
        CircleItemText(" ", " ", null, big = true, fixed = item ?: CircleRowLayout.ITEM_WIDTH, beside = false, status = CircleStatus(" "), wrap = true) { 1f }
    }
}

private enum class Slot { HEADING, GREETING, BELOW, BESIDE, PILL, NOTICE, SHOWN }

/** The side's column with the Game Pass card ([XboxStartFit]): it measures its parts as drawn, takes the first layout that fits and breathes around the focused part. */
@Composable
private fun XboxCardColumn(
    title: String, start: XboxStart, focused: String?, circles: @Composable (scale: Float, item: Float?, gap: Float?, beside: Boolean) -> Unit,
    settings: @Composable () -> Unit, card: @Composable (GamePassCardFit.Room) -> Unit,
) {
    val f = XboxStartFit
    val stage = LocalStage.current
    val quiet = remember { EntranceStagger(enabled = false) }
    val width = xboxContentWidth(stage)
    val part = when (focused) {
        StartFocus.CARD -> XboxStartFit.Part.CARD
        StartFocus.SETTINGS -> XboxStartFit.Part.PILL
        else -> XboxStartFit.Part.ROW
    }
    SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
        val k = stage.dpPerPx * density
        fun probe(slot: Slot, most: Float? = null, wide: Boolean = false, content: @Composable () -> Unit): Float =
            (subcompose(slot) { CompositionLocalProvider(LocalEntranceStagger provides quiet, content = content) }
                .map { it.measure(Constraints(maxWidth = most?.let { w -> (w * k).toInt() } ?: constraints.maxWidth)) }.maxOfOrNull { if (wide) it.width else it.height } ?: 0) / k
        val items = start.side.items
        val pill = probe(Slot.PILL, wide = true) { PillButton(start.side.pill, Symbols.SETTINGS, {}) }
        // The card is never wider than this, and the notice ends where it does
        val noticeWidth = f.noticeWidth(minOf(width, GamePassCardFit.WIDTH), pill)
        fun rowWidth(circle: Float) = stage.stageWidth - CircleRowLayout.logoStart(stage.safe.left, circle) - CircleRowLayout.clockEnd(stage.safe.right, CircleRowLayout.LABEL_SLIDE)
        val besides = subcompose(Slot.BESIDE) { CompositionLocalProvider(LocalEntranceStagger provides quiet) { items.forEach { CircleItemText(it.label, it.meta, null, true, null, true, it.status) { 1f } } } }
            .map { it.measure(Constraints(maxWidth = constraints.maxWidth)) }
        val parts = XboxStartFit.Parts(
            heading = probe(Slot.HEADING) { Heading(title, start.side.sub, small = true) },
            greeting = probe(Slot.GREETING) { Heading(title, small = true) },
            below = probe(Slot.BELOW, f.ITEM_SMALL) { items.forEach { CircleItemText(it.label, it.meta, null, true, f.ITEM_SMALL, false, it.status, wrap = true) { 1f } } },
            beside = (besides.maxOfOrNull { it.height } ?: 0) / k,
            line = probe(Slot.NOTICE) { XboxNotice(start.side.notice, TextAlign.Start, Modifier.width(noticeWidth.px)) },
            texts = besides.map { it.width / k },
        )
        val fit = f.choose(parts, XboxStartFit.Room(SettingsLayout.area(stage).height, width, isTablet(stage), rowWidth(f.CIRCLE_LOW)), items.size)
        val besideGap = if (fit.beside) f.besideGap(parts.texts, fit.circle, rowWidth(fit.circle)) else null
        val shown = subcompose(Slot.SHOWN) {
            val column: @Composable () -> Unit = {
                Heading(title, start.side.sub.takeIf { fit.sub }, small = true)
                BreathingGap(fit, part, 0)
                circles(fit.circle / CircleRowLayout.BIG_CIRCLE, fit.item, besideGap ?: f.ITEM_GAP, fit.beside)
                BreathingGap(fit, part, 1)
                card(fit.card)
                BreathingGap(fit, part, 2)
                Row(Modifier.width(fit.card.width.px).heightIn(min = PILL_HEIGHT.px),
                    // In a column that scrolls at the notice's top, where the pill shows without scrolling
                    verticalAlignment = if (fit.scroll) Alignment.Top else Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(f.NOTICE_GAP.px)) {
                    settings()
                    XboxNotice(start.side.notice, TextAlign.Start, Modifier.staggerEntrance().calmBackdrop().widthIn(max = noticeWidth.px))
                }
            }
            if (fit.scroll) CenterColumn(gap = 0f, scroll = true) { column() }
            else Box(Modifier.fillMaxSize().contentAreaPadding(), contentAlignment = Alignment.TopCenter) {
                EntranceScope {
                    // The top stays while the gaps breathe; measured at its full height, it never scrolls
                    Column(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).padding(top = fit.top.px)
                        .then(if (stage.compact) Modifier.fillMaxWidth().padding(horizontal = Compact.MARGIN.px) else Modifier.fillMaxWidth()),
                        horizontalAlignment = Alignment.CenterHorizontally) { column() }
                }
            }
        }.single().measure(Constraints.fixed(constraints.maxWidth, constraints.maxHeight))
        layout(constraints.maxWidth, constraints.maxHeight) { shown.place(0, 0) }
    }
}

/** The content's width between the bars' edges, stage px (as [StartColumn]'s; a compact stage's column keeps no margin more here). */
private fun xboxContentWidth(stage: StageMetrics): Float =
    stage.stageWidth - StatusBarLayout.edge(stage.safe.left) - StatusBarLayout.edge(stage.safe.right)

private fun isTablet(stage: StageMetrics): Boolean = RoomShare.tablet(stage.compact, SettingsLayout.area(stage).height)

/** The [index]th gap of [XboxStartFit]: it opens for the focused [part] and closes after it, as every breathing group ([Breathing]); a TV and reduced motion change it at once. */
@Composable
private fun BreathingGap(fit: XboxStartFit.Fit, part: XboxStartFit.Part, index: Int) {
    val target = fit.gaps.getValue(part)[index]
    val last = remember { floatArrayOf(target) }
    val opens = target > last[0]
    last[0] = target
    val gap = animateFloatAsState(target, when {
        LocalReducedMotion.current || TvLook.on -> snap()
        opens -> tween(Breathing.OPEN, easing = EaseOut)
        else -> tween(Breathing.CLOSE, easing = Motion.EaseInOut)
    }, label = "xboxGap")
    val k = stageUnit()
    Spacer(Modifier.layout { measurable, _ ->
        val height = (gap.value * k).toInt()
        val placeable = measurable.measure(Constraints.fixed(0, height))
        layout(0, height) { placeable.place(0, 0) }
    })
}

@Composable
private fun XboxNotice(text: String, align: TextAlign, modifier: Modifier) {
    val colors = onBackdrop()
    BasicText(text, modifier, style = TextStyle(color = colors.text3, fontFamily = Figtree, fontSize = 20.tpx, lineHeight = 1.4.em, textAlign = align, shadow = colors.backdropInk()))
}

/** The side without an account: the ways to play, each through the sign-in, the settings and the notice ([XboxEntryFit]). */
@Composable
private fun XboxSetupColumn(
    title: String, side: StartSide, cloud: Boolean, target: (String) -> Modifier, onFocus: (String) -> Unit, settings: @Composable () -> Unit, onPick: (XboxWant) -> Unit,
) {
    val stage = LocalStage.current
    val quiet = remember { EntranceStagger(enabled = false) }
    val width = xboxContentWidth(stage)
    val entries = listOfNotNull(
        SetupEntry(StartFocus.ENTRY, Symbols.CONSOLE_XBOX, R.string.xbox_entry_console, R.string.xbox_entry_console_text, XboxWant.CONSOLE),
        SetupEntry(StartFocus.ENTRY_CLOUD, Symbols.CLOUD, R.string.xbox_entry_cloud, R.string.xbox_entry_cloud_text, XboxWant.CLOUD).takeIf { cloud },
    )
    @Composable fun Cards(fit: XboxEntryFit.Fit, live: Boolean) {
        val cards: @Composable (Modifier) -> Unit = { modifier ->
            entries.forEach { e -> EntryCard(e, fit, modifier, if (live) target(e.key) else Modifier, { if (live) onFocus(e.key) }) { onPick(e.want) } }
        }
        if (fit.stacked) Column(verticalArrangement = Arrangement.spacedBy(fit.gap.px)) { cards(Modifier) }
        else Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(fit.gap.px)) { cards(Modifier.fillMaxHeight()) }
    }
    SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
        val k = stage.dpPerPx * density
        fun probe(slot: Any, wide: Boolean = false, content: @Composable () -> Unit): Float =
            (subcompose(slot) { CompositionLocalProvider(LocalEntranceStagger provides quiet, content = content) }
                .map { it.measure(Constraints(maxWidth = constraints.maxWidth)) }.maxOfOrNull { if (wide) it.width else it.height } ?: 0) / k
        val area = SettingsLayout.area(stage).height
        val heading = probe(Slot.HEADING) { Heading(title, side.sub, small = true) }
        val pill = probe(Slot.PILL, wide = true) { PillButton(side.pill, Symbols.SETTINGS, {}) }
        val besideWidth = XboxStartFit.noticeWidth(width, pill)
        val under = probe(Slot.NOTICE) { XboxNotice(side.notice, TextAlign.Center, Modifier.widthIn(max = minOf(width, SETUP_NOTICE).px)) }
        val beside = maxOf(PILL_HEIGHT, probe(Slot.BESIDE) { XboxNotice(side.notice, TextAlign.Start, Modifier.width(besideWidth.px)) })
        val options = XboxEntryFit.options(entries.size, width)
        // The gap keeps the focused card's reach and the focus air; its best is today's column's
        fun least(card: Float) = kotlin.math.ceil(ENTRY_LOOK.reach(card) + FocusSpacing.AIR)
        class Plan(val cards: XboxEntryFit.Fit, val noticeBeside: Boolean, val sub: Boolean, val gap: Float, val spare: Float)
        val heights = options.associateWith { o -> probe(o) { Cards(o, live = false) } }
        // The line under the greeting goes last: what the page needs is said on the next one again
        val greeting = probe(Slot.GREETING) { Heading(title, small = true) }
        val tries = options.flatMap { o -> listOf(Triple(o, false, true), Triple(o, true, true)) } + options.filter { it.tight }.map { Triple(it, true, false) }
        val plan = tries.map { (o, side, sub) ->
            val cards = heights.getValue(o)
            // Beside a notice taller than the pill the pill's focus reach is inside the line
            val line = if (side) beside + maxOf(0f, XboxStartFit.PILL_REACH - (beside - PILL_HEIGHT) / 2f) else PILL_HEIGHT + under
            val rest = area - (if (sub) heading else greeting) - cards - line
            val gaps = if (side) 2 else 3
            val floor = least(cards)
            Plan(o, side, sub, (rest / gaps).coerceIn(floor, SETUP_GAP), rest - gaps * floor)
        }.let { plans -> plans.firstOrNull { it.spare >= 0f } ?: plans.maxBy { it.spare } }
        val shown = subcompose(Slot.SHOWN) {
            val column: @Composable () -> Unit = {
                Heading(title, side.sub.takeIf { plan.sub }, small = true)
                Spacer(Modifier.size(0.px, plan.gap.px))
                Cards(plan.cards, live = true)
                Spacer(Modifier.size(0.px, plan.gap.px))
                if (plan.noticeBeside) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(XboxStartFit.NOTICE_GAP.px)) {
                    settings()
                    XboxNotice(side.notice, TextAlign.Start, Modifier.staggerEntrance().calmBackdrop().width(besideWidth.px))
                } else {
                    settings()
                    Spacer(Modifier.size(0.px, plan.gap.px))
                    XboxNotice(side.notice, TextAlign.Center, Modifier.staggerEntrance().calmBackdrop().widthIn(max = minOf(width, SETUP_NOTICE).px))
                }
            }
            if (plan.spare < 0f) CenterColumn(gap = 0f, scroll = true) { column() }
            else Box(Modifier.fillMaxSize().contentAreaPadding(), contentAlignment = Alignment.Center) {
                EntranceScope { Column(Modifier.wrapContentHeight(unbounded = true), horizontalAlignment = Alignment.CenterHorizontally) { column() } }
            }
        }.single().measure(Constraints.fixed(constraints.maxWidth, constraints.maxHeight))
        layout(constraints.maxWidth, constraints.maxHeight) { shown.place(0, 0) }
    }
}

/** The best gap of the column without an account, and its notice's widest line. */
private const val SETUP_GAP = 64f
private const val SETUP_NOTICE = 1200f

private class SetupEntry(val key: String, val icon: String, val title: Int, val text: Int, val want: XboxWant)

/** An entry card's focus look: it grows by 4 %, a 5 px ring 5 outside (the tile's ring on a larger body). */
internal val ENTRY_LOOK = FocusLook(1.04f, outset = 5f, band = 5f)

@Composable
private fun EntryCard(entry: SetupEntry, fit: XboxEntryFit.Fit, modifier: Modifier, target: Modifier, onFocus: () -> Unit, onClick: () -> Unit) {
    val c = XboxEntryFit
    val colors = LocalDelosColors.current
    val shape = RoundedCornerShape(c.RADIUS.px)
    var focused by remember { mutableStateOf(false) }
    val tall = fit.look == XboxEntryFit.Look.TALL
    val fade = tween<androidx.compose.ui.graphics.Color>(Motion.FADE, easing = Motion.Ease)
    val discFill by androidx.compose.animation.animateColorAsState(if (focused) colors.fill else colors.fill.copy(alpha = .34f), fade, label = "entryDisc")
    val discInk by androidx.compose.animation.animateColorAsState(if (focused) colors.onFill else colors.accentText, fade, label = "entryInk")
    val disc: @Composable () -> Unit = {
        val size = if (tall) c.DISC else c.DISC_LOW
        Box(Modifier.size(size.px).clip(CircleShape).background(discFill), contentAlignment = Alignment.Center) { Symbol(entry.icon, (size * .54f).tpx, discInk, filled = focused) }
    }
    val texts: @Composable () -> Unit = {
        val align = if (tall) TextAlign.Center else TextAlign.Start
        BasicText(stringResource(entry.title), style = TextStyle(color = colors.text, fontFamily = Unbounded, fontWeight = FontWeight.SemiBold, fontSize = (if (tall) 30 else 28).tpx,
            lineHeight = 1.2.em, letterSpacing = (-.01).em, textAlign = align))
        BasicText(stringResource(entry.text), Modifier.padding(top = (if (tall) 12 else 8).px),
            style = TextStyle(color = colors.text2, fontFamily = Figtree, fontSize = (if (tall) 24 else 22).tpx, lineHeight = 1.4.em, textAlign = align))
    }
    val body = modifier.staggerEntrance().then(target).width(fit.width.px)
        .focusEffects(onClick = onClick, corner = c.RADIUS, focusScale = ENTRY_LOOK.scale, ring = FocusRing(ENTRY_LOOK.band, ENTRY_LOOK.outset), glow = FocusGlow(26f, 70f, -16f),
            onFocusChange = { focused = it; if (it) onFocus() })
        .glassHalo(shape).clip(shape).glass(GlassRole.PANEL, colors.surface2, shape).border(1.px, colors.line, shape)
    if (tall) Column(body.padding(StartFit.CARD_PAD.px), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        disc()
        Spacer(Modifier.size(0.px, 24.px))
        texts()
    } else Row(body.padding(horizontal = FocusSpacing.AIR.px, vertical = (if (fit.tight) c.PAD_TIGHT else FocusSpacing.AIR).px), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.px)) {
        disc()
        Column(Modifier.weight(1f)) { texts() }
    }
}
