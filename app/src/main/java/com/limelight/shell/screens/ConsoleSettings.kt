package com.limelight.shell.screens

import com.limelight.shell.platform.SharedPreferences
import com.limelight.shell.platform.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.limelight.shell.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import com.limelight.shell.platform.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.limelight.R
import com.limelight.shell.side.PlatformSide
import com.limelight.binding.video.AmbientSettings
import com.limelight.shell.LocalShell
import com.limelight.shell.Screen
import com.limelight.shell.companion.CompanionHelp
import com.limelight.shell.companion.PublishCompanionHelp
import com.limelight.shell.companion.settingValue
import com.limelight.shell.companion.companionShowsHelp
import com.limelight.shell.companion.helpShort
import com.limelight.shell.companion.hidesDescription
import com.limelight.shell.data.ProfileStore
import com.limelight.shell.platform.ShellText
import com.limelight.shell.settings.*
import com.limelight.shell.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A titled group of rows of a console's settings, by the rows' keys. */
internal data class ConsoleSection(@StringRes val title: Int, val keys: List<String>)

/** A tab of a console's settings (an enum each): its [label] and [icon] and its rows in [sections]. */
internal interface ConsoleTab {
    val name: String
    @get:StringRes val label: Int
    val icon: String
    val sections: List<ConsoleSection>

    /** Its subpages, whose rows are the [sections]' (none: the tab lists its rows itself). */
    val pages: List<SettingsPage> get() = emptyList()

    /** Its rows are settings, saved as they change; an account's are not, so its help has no autosave note. */
    val saves: Boolean get() = true

    /** The section row [key] stands in, by its title. */
    fun section(key: String): Int = sections.first { key in it.keys }.title
}

/**
 * The console settings search's entries: every row of every shown tab in [rowsByTab], found by its summary, help details and the
 * catalog's search [terms] (a row of the console alone has none); [way]: where it stands in its tab; a result calls [open] with its own tab and row.
 */
internal fun <T : ConsoleTab> consoleSearchEntries(
    rowsByTab: Map<T, List<ConsoleRow>>, text: (Int) -> String, terms: (String) -> String?, way: (T, String) -> String = { tab, key -> text(tab.section(key)) },
    open: (T, String) -> Unit,
): List<SettingsSearchEntry> = rowsByTab.flatMap { (tab, rows) ->
    rows.map { row ->
        SettingsSearchEntry(row.key, row.icon, row.label, text(tab.label), way(tab, row.key),
            "${row.summary} ${row.detail} ${terms(row.key).orEmpty()}") { open(tab, row.key) }
    }
}

/** The help a row shows ([note], the console's, where it has none of its own; null: nothing focused). */
internal fun consoleHelpDetail(row: ConsoleRow?, note: String): String = row?.detail?.takeIf { it.isNotBlank() } ?: note

/**
 * What the compact help dock shows of [row] (null: nothing focused, the tab's icon and [tabTitle] over [note]): its icon, its name, what
 * restarts its help's scroll and whether the chips' legend shows. The dock measures every row's for its one height ([HelpDock]).
 */
internal fun consoleHelpDockEntry(row: ConsoleRow?, tabIcon: String, tabTitle: String, note: String): DockEntry =
    if (row == null) DockEntry(tabIcon, tabTitle, null to note, false)
    else DockEntry(row.icon, row.label, row.key to consoleHelpDetail(row, note), row.impact != null)

/** One row of the screen: a classic setting from the catalog or one of the console alone. */
internal class ConsoleRow(
    val key: String,
    val icon: String,
    val label: String,
    val summary: String,
    val detail: String,
    val value: RowValue,
    val enabled: Boolean = true,
    val impact: SettingImpact? = null,
    /** DELOS Pearl's and DELOS Tide's rows: the background benchmark's result (the row's dot and its help's badge). */
    val gpuFit: com.limelight.shell.settings.GpuFitNote? = null,
    /** The second line of a subpage's entry and of its advanced rows' switch. */
    val line: String? = null,
)

/**
 * The settings screen of a console platform (PlayStation, XBOX), on the settings screen's layout: the title, the L1 / R1 tab row over
 * [tabs], the list of [rowsOf] a tab with the gliding plate and the description panel (a dock on a compact stage; the companion window
 * shows it on a dual-screen device). It opens on [startTab]'s [startRow], once [ready] (the device's abilities are read). [note]: what these
 * settings are for, shown while no row is focused. [search]: the search over all rows instead ([terms]: a row's other names); a result opens
 * the screen [open] gives for its tab and row, the search button the one of [openSearch]. [extra]: what a row's help shows under its text.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun <T : ConsoleTab> ConsoleSettings(
    tabs: List<T>, startTab: String?, startRow: String?, ready: Boolean, side: PlatformSide, note: String, rowsOf: @Composable (T) -> List<ConsoleRow>,
    search: Boolean, terms: (String) -> String?, open: (tab: String, row: String) -> Screen, openSearch: (tab: String, row: String?) -> Screen,
    extra: @Composable ColumnScope.(ConsoleRow?) -> Unit = {},
) {
    val shell = LocalShell.current
    val res = textResources()
    val feedback = LocalFeedback.current
    var tabIndex by rememberSaveable { mutableIntStateOf(tabs.indexOfFirst { it.name == startTab }.coerceAtLeast(0)) }
    // The header, L1 / R1 and taps follow the selected tab at once; the content, its focus and its help the one it shows, which turns
    // to the selected one (TabTurn)
    val selected = tabs[tabIndex.coerceIn(0, tabs.lastIndex)]
    val allPages = remember(tabs) { tabs.flatMap { it.pages } }
    // Back from a screen opened here (internet play's sign-in), and a search result: its tab, its subpage and its row
    val place = rememberSaveable(saver = SettingsPlace.saver(allPages)) { SettingsPlace().apply { reveal(startRow, allPages) } }
    val turn = rememberSettingsTurn(selected, place.page, { tabs.indexOf(it) }, tabs.size)
    val shown = turn.shown
    val tab = shown.tab
    val transfer = rememberFocusTransfer()
    var landing by remember { mutableStateOf(startRow) }
    fun paged(tab: T, all: List<ConsoleRow>, page: SettingsPage?): PagedRows<ConsoleRow> = PagedRows(all, { it.key }, tab.pages, page, place.advanced, { one, _ ->
        val line = pageLine(res, one) { key -> all.firstOrNull { it.key == key }?.value }
        ConsoleRow(one.entry, one.icon, res.getString(one.label), res.getString(one.help), pageHelp(res, one, line), RowValue.Action {
            transfer.request()
            landing = null
            place.open(one)
        }, line = line.ifEmpty { null })
    }) { hidden ->
        val names = hidden.map { it.label }
        ConsoleRow(SettingsPage.ADVANCED, Symbols.ADVANCED, res.getString(R.string.debug_advanced_label), advancedLine(names), advancedHelp(res, names),
            RowValue.Toggle(place.advanced) { place.advanced = it }, line = advancedLine(names))
    }
    if (search) {
        val rowsByTab = tabs.associateWith { shown -> key(shown) { rowsOf(shown).let { rows -> if (shown.pages.isEmpty()) rows else paged(shown, rows, null).list + rows } } }
        var found by remember { mutableStateOf<String?>(null) }
        rowsByTab.values.firstNotNullOfOrNull { rows -> rows.firstOrNull { it.key == found } }?.let { row ->
            PublishCompanionHelp(CompanionHelp(row.key, row.icon, row.label, row.detail, short = helpShort(row.summary, row.detail, row.label), side = side,
                unavailable = !row.enabled, value = settingValue(res, row.value), impact = row.impact))
        }
        SettingsSearch(consoleSearchEntries(rowsByTab, { res.getString(it) },
            terms, { shown, row -> if (shown.pages.isEmpty()) res.getString(shown.section(row)) else pageWay(res, shown.pages, row).orEmpty() },
        ) { shown, row -> shell.navigate(open(shown.name, row)) }, onFocused = { found = it })
        return
    }
    val paged = paged(tab, rowsOf(tab), shown.page)
    val rows = paged.shown
    var focusedKey by remember(shown) { mutableStateOf<String?>(null) }
    val focused = rows.firstOrNull { it.key == focusedKey }
    val window = LocalWindowInfo.current
    val scroll = remember(shown) { ScrollState(0) }
    val navigation = key(shown) { rememberFocusedListNavigation(rows.map { it.key }) }
    val stage = LocalStage.current
    val k = stage.dpPerPx * LocalDensity.current.density
    val compact = stage.shape == StageShape.COMPACT
    val room = SettingsLayout.listRoom(compact) * k
    val bringIntoView = rememberMarginBringIntoView(scroll, before = room, after = room, stagePx = k, toEnds = true)
    fun changeTab(next: Int) {
        if (next == tabIndex) return
        transfer.request()
        place.leave()
        landing = null
        tabIndex = next
    }
    PageBack(place.page) {
        transfer.request()
        landing = place.close()
    }
    DisposableEffect(shell, tabIndex, tabs) {
        val handler: (Int) -> Unit = { dir ->
            changeTab(Math.floorMod(tabIndex + dir, tabs.size))
            feedback.play(Cue.TAB)
        }
        shell.onShoulder = handler
        onDispose { if (shell.onShoulder === handler) shell.onShoulder = null }
    }
    LaunchedEffect(shown, navigation, ready) {
        // Closing a page: the row to land on is the next view's
        if (!ready || shown != SettingsView(selected, place.page)) return@LaunchedEffect
        val first = landing?.takeIf { key -> rows.any { it.key == key } } ?: rows.firstOrNull()?.key ?: return@LaunchedEffect
        landing = null
        snapshotFlow { window.isWindowFocused }.first { it }
        withFrameNanos { }
        withFrameNanos { }
        feedback.silenceNextFocus()
        navigation.requester(first).requestFocus()
    }
    val helpTitle = focused?.label ?: res.getString(tab.label)
    val helpBody = focused?.detail?.takeIf { it.isNotBlank() } ?: note
    val help = CompanionHelp(
        identity = focused?.key ?: "${side.name}:${tab.name}",
        icon = focused?.icon ?: tab.icon,
        title = helpTitle,
        body = helpBody,
        short = helpShort(focused?.summary, helpBody, helpTitle),
        side = side,
        unavailable = focused?.enabled == false,
        value = settingValue(res, focused?.value),
        impact = focused?.impact,
        savedNote = tab.saves,
    )
    PublishCompanionHelp(help)
    val hideDescription = hidesDescription(companionShowsHelp(), help)
    val margin = SettingsLayout.margin(stage)
    val bottom = SettingsLayout.bottom(stage)
    val listTop = SettingsLayout.listTop(stage)
    val headerTabs = tabs.map { HeaderTab(it.icon, res.getString(it.label)) }
    // Search, as in the PC settings: X or the circle opens it on this console's rows; a result opens its tab and row here
    val focusedForSearch by rememberUpdatedState(focusedKey)
    DisposableEffect(shell, selected) {
        val handler: () -> Unit = {
            feedback.play(Cue.OPEN)
            shell.navigate(openSearch(selected.name, focusedForSearch))
        }
        shell.onSettingsSearch = handler
        onDispose { if (shell.onSettingsSearch === handler) shell.onSettingsSearch = null }
    }
    val list: @Composable (Modifier) -> Unit = { listModifier ->
        // The rows stand on the side's background itself
        CompositionLocalProvider(LocalBringIntoViewSpec provides bringIntoView, LocalEntranceStagger provides rememberEntranceStagger(shown)) {
            key(shown) {
                // One ring glides between the rows; the host carries the list's viewport, so the ring fades with the rows
                SettingRowList(listModifier.settingListViewport(stage, scroll, SettingsLayout.listFade(compact))) {
                    Column(Modifier.fillMaxSize().focusedListBoundary(navigation).smoothWheelScrolling(scroll).verticalScroll(scroll)
                        .padding(start = (18f + SETTING_LIST_ROOM).px, end = (18f + SETTING_LIST_ROOM).px, top = 14.px, bottom = 140.px),
                        verticalArrangement = Arrangement.spacedBy(SETTING_ROWS.gap.px)) {
                        val laidOut = com.limelight.shell.ui.stagedRows(shown, paged.list.size, rows.indexOfFirst { it.key == landing })
                        SettingsRows(paged, { it.key }, { row -> if (tab.pages.isEmpty()) res.getString(tab.section(row.key)) else paged.page?.let { pageHeading(res, it, row.key) } },
                            place.advanced, laidOut) { row, at ->
                            SettingRow(row.icon, row.label, row.value, at.focusedListRow(navigation, row.key),
                                enabled = row.enabled, impact = row.impact, beta = isBetaSetting(row.key),
                                danger = row.key == com.limelight.shell.settings.IGNORE_LIMITS_KEY,
                                subtitle = row.line ?: settingSubtitle(res, row.key), status = row.gpuFit?.takeIf { SettingsHelp.showsGpuFitDot(row.key) }?.state?.tone(), onFocused = { focusedKey = row.key })
                        }
                    }
                }
            }
        }
    }
    val searchBreath = remember { com.limelight.shell.ui.FocusBreath() }
    Box(Modifier.fillMaxSize()) {
        FocusTransferTarget(transfer, holds = { turn.leaving })
        // "Settings", as on PC (#179): the status bar's badge says which ones
        SettingsHeader(SettingsLayout.top(stage), headerTabs, tabIndex.coerceIn(0, tabs.lastIndex), ::changeTab,
            title = { SettingsTitle(place.page, res.getString(selected.label)) }, buttonBreath = searchBreath, list = navigation) {
            SearchCircle(searchBreath, navigation, { focusedKey }) { shell.onSettingsSearch?.invoke() }
        }
        if (compact) {
            // The list at full width and the description as a dock under it; where the dock leaves fewer than three whole rows the description
            // stands beside the list instead, the rows on two lines (SettingsFit)
            if (!hideDescription && SettingsFit.variant(stage, listTop + 14f) == SettingsFit.Variant.BESIDE) {
                Row(Modifier.fillMaxSize().padding(start = margin.px, end = margin.px, top = listTop.px, bottom = bottom.px).tabSwipe(turn),
                    horizontalArrangement = Arrangement.spacedBy(SettingsFit.PANEL_GAP.px)) {
                    CompositionLocalProvider(LocalRowValueUnder provides true) { list(Modifier.weight(1f)) }
                    ConsoleSettingsPanel(tab, focused, Modifier.width(SettingsFit.panelWidth(stage).px).fillMaxHeight(), note, extra, dock = false)
                }
            } else Column(Modifier.fillMaxSize().padding(start = margin.px, end = margin.px, top = listTop.px, bottom = bottom.px).tabSwipe(turn),
                verticalArrangement = Arrangement.spacedBy(HelpDockLayout.LIST_GAP.px)) {
                list(Modifier.weight(1f).fillMaxWidth())
                if (!hideDescription) {
                    val dockHeight = HelpDockLayout.height(stage.stageHeight, listTop + 14f, bottom, SettingsLayout.tallRow(stage))
                    ConsoleSettingsPanel(tab, focused, Modifier.fillMaxWidth().heightIn(max = dockHeight.px), note, extra, dock = true, rows = paged.whole)
                }
            }
        } else {
            Row(Modifier.fillMaxSize().padding(start = margin.px, end = margin.px, top = listTop.px, bottom = bottom.px).tabSwipe(turn),
                horizontalArrangement = Arrangement.spacedBy(56.px)) {
                list(Modifier.weight(1f))
                if (!hideDescription) ConsoleSettingsPanel(tab, focused, Modifier.width(SettingsFit.widePanel(stage).px).fillMaxHeight(), note, extra, dock = false)
            }
        }
    }
}

/**
 * The description panel (a dock on a compact stage): the focused row's icon, name and help, or the tab and what this screen is for when
 * nothing is focused; the impact legend while the row has chips, and the autosave note.
 */
@Composable
private fun ConsoleSettingsPanel(
    tab: ConsoleTab, focused: ConsoleRow?, modifier: Modifier, note: String, extra: @Composable ColumnScope.(ConsoleRow?) -> Unit,
    /** The compact dock under the list; otherwise the panel beside it (16:9, or a compact stage's [SettingsFit.Variant.BESIDE]). */
    dock: Boolean,
    /** The rows of the list: the dock takes the height of the longest help among them (HelpDock). */
    rows: List<ConsoleRow> = emptyList(),
) {
    val colors = LocalDelosColors.current
    val res = textResources()
    val compact = LocalStage.current.shape == StageShape.COMPACT
    val icon = focused?.icon ?: tab.icon
    val title = focused?.label ?: res.getString(tab.label)
    val detail = consoleHelpDetail(focused, note)
    // The help of [row] (null: the tab's); the dock measures it for every row of the list (HelpDock)
    val body: @Composable ColumnScope.(ConsoleRow?) -> Unit = { row ->
        // The compact dock has no room between its icon and name: the benchmark's result opens its body
        if (dock) row?.gpuFit?.let { GpuFitHelp(it) }
        BasicText(consoleHelpDetail(row, note), style = TextStyle(color = colors.text2, fontFamily = Figtree, fontSize = (if (dock) 21 else 22).tpx, lineHeight = 1.45.em))
        if (row?.enabled == false) BasicText(stringResource(R.string.settings_screen_unavailable),
            style = TextStyle(color = colors.text3, fontFamily = Figtree, fontSize = 18.tpx))
        extra(row)
    }
    val savedNote: @Composable ColumnScope.() -> Unit = {
        if (tab.saves) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.px)) {
            Symbol(Symbols.CHECK_CIRCLE, 20.tpx, colors.text3)
            BasicText(stringResource(R.string.settings_game_saved_note), style = TextStyle(color = colors.text3, fontFamily = Figtree, fontSize = 17.tpx))
        }
    }
    if (dock) {
        val tabTitle = res.getString(tab.label)
        HelpDock(modifier, rows, focused, { row -> consoleHelpDockEntry(row, tab.icon, tabTitle, note) }, footer = savedNote, body = body)
        return
    }
    SettingsHelpPanel(modifier, icon, focused?.key to detail, title, focused?.gpuFit,
        body = {
            body(focused)
            // A compact stage's narrow panel keeps the chips' legend right under the help
            if (compact && focused?.impact != null) ImpactLegend(wrap = true)
        },
        foot = {
            if (!compact && focused?.impact != null) ImpactLegend()
            savedNote()
        },
    )
}

