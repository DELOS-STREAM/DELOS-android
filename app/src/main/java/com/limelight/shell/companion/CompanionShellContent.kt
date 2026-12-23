package com.limelight.shell.companion

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.limelight.shell.ui.tpx
import com.limelight.shell.ui.Symbol
import com.limelight.shell.data.PlaytimeFormat
import com.limelight.shell.data.LastStreamed
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.limelight.R
import com.limelight.shell.data.NativeHdr
import com.limelight.shell.platform.stringResource
import com.limelight.shell.ui.LocalDelosColors
import com.limelight.shell.ui.Symbols
import com.limelight.shell.ui.px
import com.limelight.shell.ui.textResources

/**
 * The game focused on the main panel (docs/DUAL_SCREEN.md, "The game page"): its logo on the bare black (its name
 * without one), one quiet line of facts, the description with the room it needs, how far the player is, and the buttons ([CompanionGame.buttons]), the only
 * boxes. No picture: its end would show the panel's edge. While another game runs a line
 * says so and the buttons are the two ways on; the game's settings wait until that is decided.
 */
internal data class GamePage(val game: CompanionGame) : CompanionPage {
    override val key: String get() = "game/${game.key}"
    override val priority: Int get() = PagePriority.GAME

    @Composable
    override fun Content() {
        CompanionFullPage {
            GameText(game, Modifier.weight(1f).fillMaxWidth())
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
private fun GameText(game: CompanionGame, modifier: Modifier) {
    val res = textResources()
    val fit = rememberTextFit()
    val colors = LocalDelosColors.current
    val width = pageWidth() - 2 * GameFit.PAD_X
    // Only what is known for sure is told; "not verified" is a matter of the main screen's details
    val hdr = when (game.hdr) { NativeHdr.HDR -> "HDR"; NativeHdr.SDR -> "SDR"; else -> null } // l10n-ignore
    val facts = remember(game, hdr, width, fit) {
        GameFit.facts(game.year?.toString(), game.studio, game.genres, hdr, if (game.rating == null) 0f else SCORE_WIDTH, width, fit.at(GameFit.FACT))
    }
    val (size, lines) = remember(game.name, width, fit) { GameFit.title(game.name, width) { fit.at(it, display = true, weight = FontWeight.Bold) } }
    val played = game.playtime.totalMillis > 0
    BoxWithConstraints(modifier) {
        val title = if (game.logo != null) LOGO_LEAST else size * lines * GameFit.TITLE_LINE
        val (progress, textLines) = GameFit.room(maxHeight.units(), title, facts.isNotEmpty() || game.rating != null, game.otherRunning != null, played || game.completionSeconds != null)
        // A description whose first sentence is too long is left out: there is nothing shorter to say about the game
        val prose = remember(game.summary, textLines, width, fit) { CompanionFit.summary(game.summary.orEmpty(), "", textLines, width, fit.at(GameFit.TEXT), "") }
        Column(
            Modifier.fillMaxSize().padding(start = GameFit.PAD_X.px, end = GameFit.PAD_X.px, top = GameFit.PAD_TOP.px, bottom = GameFit.PAD_BOTTOM.px),
            verticalArrangement = Arrangement.spacedBy(GameFit.GAP.px),
        ) {
            GameTitle(game.name, game.logo, size, lines, Modifier.weight(1f))
            if (facts.isNotEmpty() || game.rating != null) Facts(facts, game.rating)
            if (game.otherRunning != null) CompanionText(stringResource(R.string.companion_host_running, game.otherRunning), GameFit.TEXT, color = colors.accent2, lineHeight = GameFit.TEXT_LINE)
            if (prose.isNotEmpty()) CompanionText(prose, GameFit.TEXT, weight = FontWeight.Normal, maxLines = textLines, lineHeight = GameFit.TEXT_LINE)
            if (progress) Progress(game, width)
        }
    }
}

/** The [logo] on the bare black, else the [name] at [size]; at the start of the room it gets, in the middle of its height. */
@Composable
internal fun GameTitle(name: String, logo: ImageBitmap?, size: Int, lines: Int, modifier: Modifier) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
        if (logo != null) Image(logo, name, Modifier.fillMaxWidth(LOGO_WIDTH).heightIn(max = LOGO_MOST.px), alignment = Alignment.CenterStart, contentScale = ContentScale.Fit)
        else CompanionText(name, size, weight = FontWeight.Bold, maxLines = lines, lineHeight = GameFit.TITLE_LINE, display = true)
    }
}

/** What is told in one line with dots between, the critics' [score] last. */
@Composable
internal fun Facts(facts: List<String>, score: Int? = null) {
    val colors = LocalDelosColors.current
    Row(Modifier.height(GameFit.FACT_HEIGHT.px), horizontalArrangement = Arrangement.spacedBy(GameFit.FACT_GAP.px), verticalAlignment = Alignment.CenterVertically) {
        facts.forEachIndexed { i, fact ->
            if (i > 0) Dot()
            CompanionText(fact, GameFit.FACT, color = colors.text2)
        }
        if (score != null) {
            if (facts.isNotEmpty()) Dot()
            Row(horizontalArrangement = Arrangement.spacedBy(12.px), verticalAlignment = Alignment.CenterVertically) {
                Symbol(Symbols.STAR, 36.tpx, colors.accent, filled = true)
                CompanionText("$score", GameFit.FACT, color = colors.accent)
            }
        }
    }
}

@Composable
private fun Dot() = Box(Modifier.size(GameFit.FACT_DOT.px).background(LocalDelosColors.current.text3, CircleShape))

/** How far the player is: the bar against the game's length where that is known, and under it the play time, when it was last played and the length. */
@Composable
private fun Progress(game: CompanionGame, width: Float) {
    val res = textResources()
    val colors = LocalDelosColors.current
    val fit = rememberTextFit()
    fun hours(millis: Long) = PlaytimeFormat.parts(res, millis, short = true).let { "${it.number} ${it.unit}" }
    val played = stringResource(R.string.companion_shell_game_played) to hours(game.playtime.totalMillis)
    val last = if (game.playtime.totalMillis > 0) stringResource(R.string.companion_shell_game_last) to LastStreamed.format(res, game.playtime.lastStreamedMillis) else null
    val length = game.completionSeconds?.let { stringResource(R.string.companion_shell_game_length) to hours(it * 1000) }
    // The day goes first where a language is too long for all three
    val told = remember(played, last, length, width, fit) {
        val all = listOfNotNull(played, last, length)
        val used = all.sumOf { (label, value) -> fit.at(PROGRESS_TEXT, weight = FontWeight.SemiBold).width("$label  $value").toDouble() } + (all.size - 1) * 40
        if (used <= width) all else listOfNotNull(played, length)
    }
    Column(Modifier.height(GameFit.PROGRESS_HEIGHT.px), verticalArrangement = Arrangement.spacedBy(20.px, Alignment.Bottom)) {
        game.completionSeconds?.let { seconds ->
            val share = (game.playtime.totalMillis / (seconds * 1000f)).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(18.px).clip(CircleShape).background(LocalCompanionFills.current.tile)) {
                if (share > 0f) Box(Modifier.fillMaxWidth(share).widthIn(min = 18.px).fillMaxHeight().clip(CircleShape).background(Brush.horizontalGradient(listOf(colors.accent2, colors.accent))))
            }
        }
        Row(Modifier.fillMaxWidth(), if (length == null) Arrangement.spacedBy(60.px) else Arrangement.SpaceBetween) {
            told.forEach { (label, value) ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.px)) {
                    CompanionText(label, PROGRESS_TEXT, color = colors.text3, weight = FontWeight.Medium)
                    CompanionText(value, PROGRESS_TEXT)
                }
            }
        }
    }
}

/**
 * [image] when it can be read on the companion's black, else null: a logo drawn in black for a light picture would be a hole in the page. Looked at once, away
 * from the main thread; until then there is no logo either, so nothing unreadable ever shows.
 */
@Composable
internal fun rememberLogoOnBlack(image: ImageBitmap?): ImageBitmap? = key(image) {
    produceState<ImageBitmap?>(null) { if (image != null) value = image.takeIf { withContext(Dispatchers.Default) { LogoLight.readable(it) } } }.value
}

/** How light a logo is, from a few of its rows. */
internal object LogoLight {
    private const val ROWS = 24
    private const val LEAST = 60

    fun readable(image: ImageBitmap): Boolean {
        val row = IntArray(image.width)
        val step = maxOf(1, image.height / ROWS)
        var weight = 0L
        var light = 0L
        for (y in step / 2 until image.height step step) {
            image.readPixels(row, startY = y, height = 1)
            for (x in row.indices step 4) {
                val argb = row[x]
                val alpha = argb ushr 24
                weight += alpha
                light += alpha * maxOf(argb shr 16 and 255, argb shr 8 and 255, argb and 255).toLong()
            }
        }
        return weight > 0 && light / weight >= LEAST
    }
}

private const val SCORE_WIDTH = 100f
private const val PROGRESS_TEXT = 33
private const val LOGO_WIDTH = .8f
private const val LOGO_MOST = 330
private const val LOGO_LEAST = 200f
