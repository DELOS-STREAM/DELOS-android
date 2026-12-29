package com.limelight.shell.xbox

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.limelight.R
import com.limelight.shell.platform.ShellText
import com.limelight.shell.screens.ConsoleRow
import com.limelight.shell.ui.LiveEntry
import com.limelight.shell.ui.LocalRowPicker
import com.limelight.shell.ui.Reading
import com.limelight.shell.ui.RowPopup
import com.limelight.shell.ui.RowValue
import com.limelight.shell.ui.StatusTone
import com.limelight.shell.ui.Symbols
import com.limelight.shell.ui.textResources
import com.limelight.xbox.CloudServers
import com.limelight.xbox.XboxServers

/** The row's key. Not a setting of the file: the choice is kept for each account ([com.limelight.xbox.XboxPrefs.server]). */
internal const val SERVER = "xbox_server"

/** Where the service's server [name] stands, in the app's language; one that is not known by its own name. */
internal fun serverName(text: (Int) -> String, name: String): String = PLACES[name.uppercase()]?.let(text) ?: name

private val PLACES: Map<String, Int> = mapOf(
    "WESTEUROPE" to R.string.xbox_server_westeurope, "SWEDENCENTRAL" to R.string.xbox_server_swedencentral, "UKSOUTH" to R.string.xbox_server_uksouth,
    "EASTUS" to R.string.xbox_server_eastus, "EASTUS2" to R.string.xbox_server_eastus2, "NORTHCENTRALUS" to R.string.xbox_server_northcentralus,
    "SOUTHCENTRALUS" to R.string.xbox_server_southcentralus, "WESTUS" to R.string.xbox_server_westus, "WESTUS2" to R.string.xbox_server_westus2,
    "WESTUS3" to R.string.xbox_server_westus3, "MEXICOCENTRAL" to R.string.xbox_server_mexicocentral, "BRAZILSOUTH" to R.string.xbox_server_brazilsouth,
    "CHILECENTRAL" to R.string.xbox_server_chilecentral, "JAPANEAST" to R.string.xbox_server_japaneast, "KOREACENTRAL" to R.string.xbox_server_koreacentral,
    "CENTRALINDIA" to R.string.xbox_server_centralindia, "SOUTHINDIA" to R.string.xbox_server_southindia, "AUSTRALIAEAST" to R.string.xbox_server_australiaeast,
    "AUSTRALIASOUTHEAST" to R.string.xbox_server_australiasoutheast,
)

/** How good a way of [ms] is for play: up to 40 ms hardly felt, up to 90 ms felt in quick games. */
internal fun wayTone(ms: Int): StatusTone = if (ms <= 40) StatusTone.OK else if (ms <= 90) StatusTone.WARN else StatusTone.BAD

private fun reading(res: ShellText, state: CloudServers, server: String?): Reading {
    val silent = res.getString(R.string.xbox_server_silent)
    val ms = server?.let(state.ms::get) ?: if (state.failed) CloudServers.SILENT else null
    return Reading(when (ms) { null -> null; CloudServers.SILENT -> silent; else -> "$ms ms" }, ms?.takeIf { it != CloudServers.SILENT }?.let(::wayTone), listOf(silent, "888 ms")) // l10n-ignore
}

/** The list's entries: Automatic with the server Microsoft gives, the chosen one if it is not offered any more, then every server in the order of [state]. */
internal fun serverEntries(res: ShellText, state: CloudServers): List<LiveEntry> {
    fun name(server: String) = serverName(res::getString, server)
    return listOf(LiveEntry(AUTOMATIC, res.getString(R.string.xbox_settings_resolution_auto), state.automatic?.let(::name), reading(res, state, state.automatic))) +
        listOfNotNull(state.chosen?.takeIf { state.gone }?.let { LiveEntry(it, name(it), res.getString(R.string.xbox_server_unavailable), enabled = false) }) +
        state.servers.map { LiveEntry(it, name(it), if (it in state.refused) res.getString(R.string.xbox_server_refuses) else null, reading(res, state, it)) }
}

/** What the help says besides: why the chosen server does not play. */
@StringRes
internal fun serverNote(state: CloudServers): Int? = if (state.gone) R.string.xbox_server_gone else if (state.chosen != null && state.chosen in state.refused) R.string.xbox_server_refused else null

/** The row "Server" of the XBOX settings, which opens the list of [servers]. */
@Composable
internal fun serverRow(servers: XboxServers): ConsoleRow {
    val res = textResources()
    val state by servers.state.collectAsStateWithLifecycle()
    val picker = LocalRowPicker.current
    val label = res.getString(R.string.xbox_server)
    val help = res.getString(R.string.xbox_server_help)
    val note = serverNote(state)?.let { res.getString(it, serverName(res::getString, state.chosen.orEmpty())) }
    // Automatic where the chosen one cannot play: the value is what plays
    val value = state.chosen?.takeIf { note == null }?.let { serverName(res::getString, it) } ?: res.getString(R.string.xbox_settings_resolution_auto)
    return ConsoleRow(SERVER, Symbols.CLOUD, label, help, listOfNotNull(note, help).joinToString("\n\n"), RowValue.Text(value, reading(res, state, state.plays)) {
        picker?.invoke(RowPopup.Live(label, MOST, state.chosen?.takeUnless { state.gone } ?: AUTOMATIC,
            entries = {
                val now by servers.state.collectAsStateWithLifecycle()
                serverEntries(res, now)
            },
            onPick = { servers.choose(it.ifEmpty { null }) }, whileOpen = servers::opened))
    })
}

private const val AUTOMATIC = ""

/** As many as the login lists (19 on 2026-12-28), and Automatic: the card has its height before they are known. */
private const val MOST = 20
