package com.limelight.shell.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import com.limelight.R
import com.limelight.shell.data.Pc
import com.limelight.shell.data.Playtime
import com.limelight.shell.data.PlaytimeFormat
import com.limelight.shell.data.PlaytimeStore
import com.limelight.shell.data.ProfileStore
import com.limelight.shell.platform.LocalContext
import com.limelight.shell.platform.ShellText
import com.limelight.shell.ui.Figtree
import com.limelight.shell.ui.LocalDelosColors
import com.limelight.shell.ui.LocalReducedMotion
import com.limelight.shell.ui.LocalStage
import com.limelight.shell.ui.Motion
import com.limelight.shell.ui.SIDE_MENU_PADDING
import com.limelight.shell.ui.SideMenuStyle
import com.limelight.shell.ui.Unbounded
import com.limelight.shell.ui.dotGlow
import com.limelight.shell.ui.px
import com.limelight.shell.ui.rememberEffectLoop
import com.limelight.shell.ui.staggerEntrance
import com.limelight.shell.ui.textResources
import com.limelight.shell.ui.tpx
import com.limelight.shell.xbox.ScoreMark

/** The live state of the PC whose library is open, as the side menu's header shows it: a dot and a word ([label]). */
enum class SidePcState(val label: Int) {
    ONLINE(R.string.devices_status_online),
    STREAMING(R.string.shell_side_pc_streaming),
    CONNECTING(R.string.shell_side_pc_connecting),
    ASLEEP(R.string.devices_status_asleep),
    OFFLINE(R.string.devices_status_offline);

    companion object {
        /** A PC being connected to ([connecting]: a game starting on it) connects; an online one streams while it runs a game; one not online sleeps when it can be woken. */
        fun of(online: Boolean, running: Boolean, connecting: Boolean, canWake: Boolean): SidePcState = when {
            connecting -> CONNECTING
            online -> if (running) STREAMING else ONLINE
            canWake -> ASLEEP
            else -> OFFLINE
        }

        fun of(pc: Pc, connecting: Boolean): SidePcState = of(pc.online, pc.runningGameId != 0, connecting, pc.canWake)
    }
}

/** Reads the current profile's whole streaming time for the side menu's header: again whenever time is added, the profile changes or the shell resumes. */
@Composable
fun rememberProfilePlaytime(profiles: ProfileStore): Playtime {
    val context = LocalContext.current.applicationContext
    val store = remember(context) { PlaytimeStore(context) }
    val changes by store.changes.collectAsState()
    val current by profiles.profiles.collectAsState()
    val resumes = rememberResumes()
    return remember(store, current, changes, resumes) { store.total(ProfileStore.currentId(context)) }
}

/** The card's first reading: an accent [eyebrow] over its amount, each number large with its smaller unit after it. */
@Immutable
internal data class SideLead(val eyebrow: String, val amount: List<PlaytimeFormat.Parts>)

/** The card's second reading: a quiet [eyebrow] over a line of text; with [score] the Gamerscore's mark stands before it. */
@Immutable
internal data class SideAside(val eyebrow: String, val text: String, val score: Boolean = false)

/** What the header's card says: two readings with the divider between them, one alone without it, or no card at all. */
@Immutable
internal data class SideStats(val lead: SideLead?, val aside: SideAside?)

/** The profile's whole streaming time and its last stream: the card of the PC and PlayStation sides. */
@Composable
internal fun playtimeStats(playtime: Playtime): SideStats {
    val texts = rememberPlaytimeTexts(playtime, rememberResumes())
    return remember(texts) { SideStats(SideLead(texts.eyebrowTime, listOf(texts.full)), SideAside(texts.eyebrowLast, texts.last)) }
}

/** Between a number and its unit, between two amounts of one reading, on each side of the divider, and the Gamerscore's mark: stage pixels. */
private const val UNIT_GAP = 8f
private const val AMOUNT_GAP = 12f
private const val DIVIDER_GAP = 28f
private const val SCORE_MARK = 22f

/** The card's air: at its sides, over the capitals and under the values (about 28 to the eye on both), and between an eyebrow and its value. */
private const val CARD_SIDE = 30f
private const val CARD_TOP = 31f
private const val CARD_BOTTOM = 24f
private const val READING_GAP = 14f

/**
 * The width the header's stat card needs for its texts on one line at their full size, stage pixels from the card's outer edges (its
 * margin included): the side menu widens to it (`ui/Layers.kt · sideMenuWidth`) instead of shrinking or cutting a reading. 0 without a card.
 */
@Composable
internal fun sideMenuHeaderNeed(stats: SideStats): Float {
    val measurer = rememberTextMeasurer()
    val stage = LocalStage.current
    val k = stage.dpPerPx * LocalDensity.current.density
    val colors = LocalDelosColors.current
    val eyebrow = eyebrowStyle(colors.text3, shadow = null)
    val number = valueStyle(colors.text, 31, FontWeight.Bold, shadow = null)
    val unit = valueStyle(colors.text2, 21, FontWeight.SemiBold, shadow = null)
    val last = valueStyle(colors.text2, 24, FontWeight.SemiBold, shadow = null)
    fun w(text: String, style: TextStyle) = measurer.measure(text, style, maxLines = 1, softWrap = false).size.width / k
    val trail = eyebrowTrail()
    val lead = stats.lead?.let { s ->
        maxOf(w(s.eyebrow, eyebrow) + trail, s.amount.map { w(it.number, number) + UNIT_GAP + w(it.unit, unit) }.sum() + AMOUNT_GAP * (s.amount.size - 1))
    }
    val aside = stats.aside?.let { s -> maxOf(w(s.eyebrow, eyebrow) + trail, w(s.text, last) + if (s.score) stage.textPx(SCORE_MARK) + UNIT_GAP else 0f) }
    if (lead == null && aside == null) return 0f
    // margin 12 + padding [CARD_SIDE] on each side, the two gaps around the 2 px divider; +1 for rounding of the measured widths
    return 2 * (12f + CARD_SIDE) + (lead ?: 0f) + (if (lead != null && aside != null) 2 * DIVIDER_GAP + 2f else 0f) + (aside ?: 0f) + 1f
}

/**
 * The size of the card's two eyebrows, stage pixels, on a stage whose panel stops growing [over] stage pixels before their texts fit
 * ([sideMenuWidth]; Thor's lower screen, the Pocket Micro): what is left of the smallest text [size] at which they are [width] wide together,
 * never under their design size. Null: they fit.
 */
internal fun sideMenuEyebrow(size: Float, width: Float, over: Float): Float? =
    if (over <= 0f) null else maxOf(EYEBROW_SIZE, size * (1f - over / width))

/** The line under the header's name: [text], with a [state] its live dot before it, and what the dot means after it where [text] does not say it. */
data class SideLine(val text: String, val state: SidePcState? = null, val label: String? = null)

/** The open [pc]'s line: its name and live state, or that none is connected. */
internal fun pcLine(res: ShellText, pc: Pc?, connecting: Boolean): SideLine {
    val state = SidePcState.of(pc ?: return SideLine(res.getString(R.string.shell_side_not_connected)), connecting)
    return SideLine(pc.name, state, res.getString(state.label))
}

/**
 * The side menu's header on every side (prototype A, "Status card", `.a-head` / `.a-card`; the XBOX side too, owner, 2026-12-30): the
 * [avatar] and [name], under the name a [line] with its live dot, then a card in the stat-block language of the home screen with the two
 * readings of [stats], and the rule above the rows. A reading that comes while the menu is open opens its room; one that is there stands.
 */
@Composable
internal fun SideMenuHeader(avatar: @Composable BoxScope.() -> Unit, name: String, line: SideLine, stats: SideStats) {
    val colors = LocalDelosColors.current
    val lead = stats.lead
    val aside = stats.aside
    val spoken = listOfNotNull(name, listOfNotNull(line.text, line.label).joinToString(" · "), // l10n-ignore: the status lines' separator
        lead?.let { (listOf(it.eyebrow) + it.amount.flatMap { a -> listOf(a.number, a.unit) }).joinToString(" ") }, aside?.let { "${it.eyebrow} ${it.text}" }).joinToString()
    Column(Modifier.staggerEntrance().fillMaxWidth().clearAndSetSemantics { contentDescription = spoken }) {
        Row(
            Modifier.padding(horizontal = 12.px),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.px),
        ) {
            Box(Modifier.size(72.px).clip(CircleShape), contentAlignment = Alignment.Center, content = avatar)
            Column(verticalArrangement = Arrangement.spacedBy(6.px)) {
                BasicText(
                    name, style = TextStyle(color = colors.text, fontFamily = Unbounded, fontWeight = FontWeight.SemiBold, fontSize = 28.tpx),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                StatusLine(line)
            }
        }
        val still = LocalReducedMotion.current
        AnimatedVisibility(
            lead != null || aside != null,
            enter = if (still) EnterTransition.None else fadeIn(tween(Motion.FADE, easing = Motion.Ease)) + expandVertically(tween(Motion.FADE, easing = Motion.Ease)),
            exit = ExitTransition.None,
        ) { StatCard(stats, still) }
        Box(Modifier.height(28.px))
        Box(Modifier.fillMaxWidth().height(1.px).background(colors.line))
        Box(Modifier.height(14.px))
    }
}

/** The card with the readings of [stats]; one that comes later opens its room beside the other, at once with [still]. */
@Composable
private fun StatCard(stats: SideStats, still: Boolean) {
    val colors = LocalDelosColors.current
    val stage = LocalStage.current
    val measurer = rememberTextMeasurer()
    val eyebrowStyle = eyebrowStyle(colors.text3, shadow = null)
    val eyebrowsWidth = listOfNotNull(stats.lead?.eyebrow, stats.aside?.eyebrow).sumOf { measurer.measure(it, eyebrowStyle).size.width } / (stage.dpPerPx * LocalDensity.current.density)
    val need = sideMenuHeaderNeed(stats)
    val eyebrow = sideMenuEyebrow(stage.textPx(EYEBROW_SIZE), eyebrowsWidth, need - (SideMenuStyle.frame(stage, need).width - 2 * SIDE_MENU_PADDING))
    val enter = if (still) EnterTransition.None else fadeIn(tween(Motion.FADE, easing = Motion.Ease)) + expandHorizontally(tween(Motion.FADE, easing = Motion.Ease))
    Row(
        Modifier
            .padding(start = 12.px, end = 12.px, top = 28.px)
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.px))
            .background(colors.surface)
            .border(1.px, colors.line, RoundedCornerShape(24.px))
            .padding(start = CARD_SIDE.px, end = CARD_SIDE.px, top = CARD_TOP.px, bottom = CARD_BOTTOM.px),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedVisibility(stats.lead != null, enter = enter, exit = ExitTransition.None) { stats.lead?.let { LeadReading(it, eyebrow) } }
        AnimatedVisibility(stats.lead != null && stats.aside != null, enter = enter, exit = ExitTransition.None) {
            Box(Modifier.padding(horizontal = DIVIDER_GAP.px)) { StatDivider() }
        }
        AnimatedVisibility(stats.aside != null, enter = enter, exit = ExitTransition.None) { stats.aside?.let { AsideReading(it, eyebrow) } }
    }
}

@Composable
private fun LeadReading(lead: SideLead, eyebrow: Float?) {
    val colors = LocalDelosColors.current
    Column(verticalArrangement = Arrangement.spacedBy(READING_GAP.px)) {
        Eyebrow(lead.eyebrow, colors.accentText, shadow = null, size = eyebrow)
        Row(Modifier.height(StatLines.value.px), horizontalArrangement = Arrangement.spacedBy(AMOUNT_GAP.px)) {
            lead.amount.forEach { amount ->
                Row(Modifier.alignByBaseline(), horizontalArrangement = Arrangement.spacedBy(UNIT_GAP.px)) {
                    BasicText(amount.number, Modifier.alignByBaseline(), style = valueStyle(colors.text, 31, FontWeight.Bold, shadow = null), maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
                    BasicText(amount.unit, Modifier.alignByBaseline(), style = valueStyle(colors.text2, 21, FontWeight.SemiBold, shadow = null), maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
                }
            }
        }
    }
}

@Composable
private fun AsideReading(aside: SideAside, eyebrow: Float?) {
    val colors = LocalDelosColors.current
    Column(verticalArrangement = Arrangement.spacedBy(READING_GAP.px)) {
        Eyebrow(aside.eyebrow, colors.text3, shadow = null, size = eyebrow)
        Row(Modifier.height(StatLines.value.px), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UNIT_GAP.px)) {
            if (aside.score) ScoreMark(SCORE_MARK)
            BasicText(aside.text, style = valueStyle(colors.text2, 24, FontWeight.SemiBold, shadow = null), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The dot and the texts of [line] (`.a-pc`): 21 px, the text in the second text color, its label in the third, as a line without a dot is. */
@Composable
private fun StatusLine(line: SideLine) {
    val colors = LocalDelosColors.current
    val style = TextStyle(color = colors.text3, fontFamily = Figtree, fontSize = 22.tpx)
    val state = line.state
    if (state == null) {
        BasicText(line.text, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.px)) {
        SidePcDot(state)
        BasicText(line.text, Modifier.weight(1f, fill = false), style = style.copy(color = colors.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (line.label != null) {
            BasicText("·", style = style, maxLines = 1) // l10n-ignore
            BasicText(line.label, style = style, maxLines = 1, softWrap = false)
        }
    }
}

/**
 * The 12 px dot of a PC's state: green with its glow while online, the main color with a slow pulse while it streams, the second accent
 * blinking while it connects, a ring while it sleeps, grey while offline. Reduced motion: no pulse, no blink.
 */
@Composable
private fun SidePcDot(state: SidePcState) {
    val colors = LocalDelosColors.current
    val moving = com.limelight.shell.ui.LocalAmbientMotion.current && (state == SidePcState.STREAMING || state == SidePcState.CONNECTING)
    val beat = if (moving) {
        val half = if (state == SidePcState.STREAMING) 800 else 500
        androidx.compose.runtime.key(half) { rememberEffectLoop(0f, 1f, infiniteRepeatable(tween(half, easing = EASE_IN_OUT), RepeatMode.Reverse)) }
    } else null
    val ring = 2.px
    Box(
        Modifier.size(12.px).drawBehind {
            val b = beat?.value ?: 0f
            val r = size.minDimension / 2
            when (state) {
                SidePcState.ONLINE -> {
                    dotGlow(colors.status.online, r, r * 5f / 6f)
                    drawCircle(colors.status.online, r)
                }
                SidePcState.STREAMING -> {
                    // 1 → 0.8 in size, the glow 6 → 1 px
                    val scaled = r * (1f - .2f * b)
                    dotGlow(colors.accent, scaled, r * (1f - 5f / 6f * b))
                    drawCircle(colors.accent, scaled)
                }
                SidePcState.CONNECTING -> drawCircle(colors.accent2.copy(alpha = 1f - .75f * b), r)
                SidePcState.ASLEEP -> drawCircle(colors.text3, r - ring.toPx() / 2, style = Stroke(ring.toPx()))
                SidePcState.OFFLINE -> drawCircle(colors.text3, r)
            }
        },
    )
}

private val EASE_IN_OUT = CubicBezierEasing(.42f, 0f, .58f, 1f)
