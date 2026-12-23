package com.limelight.shell.companion

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.limelight.R
import com.limelight.shell.data.NativeHdr
import com.limelight.shell.platform.stringResource
import com.limelight.shell.screens.completionText
import com.limelight.shell.ui.LocalDelosColors
import com.limelight.shell.ui.Symbols
import com.limelight.shell.ui.px
import com.limelight.shell.ui.textResources

/**
 * The game focused on the main panel (docs/DUAL_SCREEN.md, "The game page"): its picture across the panel fading into the black, the name as large as it fits
 * two lines, one row of chips (HDR, the genres, the completion time), a short text and the buttons ([CompanionGame.buttons]). While another game runs the text
 * says so and the buttons are the two ways on; the game's settings wait until that is decided.
 */
internal data class GamePage(val game: CompanionGame) : CompanionPage {
    override val key: String get() = "game/${game.key}"
    override val priority: Int get() = PagePriority.GAME

    @Composable
    override fun Content() {
        GamePicture(game.image, game.hue, game.hue2)
        CompanionFullPage {
            Spacer(Modifier.weight(1f))
            Column(Modifier.fillMaxWidth().padding(start = 24.px, end = 24.px, bottom = 10.px), verticalArrangement = Arrangement.spacedBy(28.px)) { GameText(game) }
            CompanionActions(actions())
        }
    }

    @Composable
    private fun actions(): List<CompanionAction> {
        val other = game.otherRunning != null
        val resume = game.otherRunning?.let { shortLabel(stringResource(R.string.home_menu_resume_other, it), stringResource(R.string.companion_game_resume_other)) }.orEmpty()
        return game.buttons.filter { !other || it != ShellButton.GAME_SETTINGS }.mapIndexed { i, button ->
            val (label, icon) = when (button) {
                ShellButton.START -> R.string.home_menu_start to Symbols.PLAY_ARROW
                ShellButton.RESUME -> R.string.home_menu_resume to Symbols.PLAY_ARROW
                ShellButton.RESUME_OTHER -> R.string.companion_game_resume_other to Symbols.PLAY_ARROW
                ShellButton.QUIT_AND_START -> R.string.companion_game_quit_start to Symbols.POWER_SETTINGS_NEW
                ShellButton.GAME_SETTINGS -> R.string.home_menu_settings to Symbols.SETTINGS
            }
            CompanionAction(if (button == ShellButton.RESUME_OTHER) resume else stringResource(label), icon, { game.onAction(button) }, primary = i == 0, weight = if (i == 0 && !other) 1.6f else 1f)
        }
    }
}

/** [label] on a button of half the page when it takes at most two lines there, else the [short] one. */
@Composable
private fun shortLabel(label: String, short: String): String {
    val width = (pageWidth() - CompanionCanvas.GAP) / 2 - 2 * 30 - 60 - 22
    return if (rememberTextFit().at(34, weight = FontWeight.SemiBold).lines(label, width) <= 2) label else short
}

@Composable
private fun GameText(game: CompanionGame) {
    val res = textResources()
    val fit = rememberTextFit()
    val width = pageWidth() - 2 * 24
    val (size, lines) = remember(game.name, width, fit) { GameFit.name(game.name, GameFit.NAME_SIZES, width) { fit.at(it, display = true, weight = FontWeight.Bold) } }
    CompanionText(game.name, size, weight = FontWeight.Bold, maxLines = lines, lineHeight = 1.05f, display = true)
    // Only what is known for sure is a chip; "not verified" is a matter of the main screen's details
    val hdr = when (game.hdr) { NativeHdr.HDR -> "HDR"; NativeHdr.SDR -> "SDR"; else -> null } // l10n-ignore
    val time = game.completionSeconds?.let { completionText(res, it) }
    val chips = remember(hdr, game.genres, time, width, fit) {
        GameFit.chips(hdr, game.genres, time, width, fit.at(CHIP_TEXT, weight = FontWeight.SemiBold)) { res.getQuantityString(R.plurals.companion_genres_more, it, it) }
    }
    if (chips.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(GameFit.CHIP_GAP.px)) {
        chips.forEach { Chip(it, CHIP_TEXT, GameFit.CHIP_PADDING, 68f, LocalCompanionFills.current.box) }
    }
    if (game.otherRunning != null) CompanionText(
        stringResource(R.string.companion_host_running, game.otherRunning), 36, color = LocalDelosColors.current.accent2, maxLines = 2, lineHeight = 1.4f,
    )
    else game.summary?.takeIf { it.isNotBlank() }?.let { summary ->
        // A summary whose first sentence is too long is left out: there is nothing shorter to say about the game
        val prose = remember(summary, width, fit) { CompanionFit.summary(summary, "", SUMMARY_LINES, width, fit.at(36), "") }
        if (prose.isNotEmpty()) CompanionText(prose, 36, color = LocalDelosColors.current.text2, weight = FontWeight.Normal, maxLines = SUMMARY_LINES, lineHeight = 1.4f)
    }
}

private const val CHIP_TEXT = 32
private const val SUMMARY_LINES = 3
