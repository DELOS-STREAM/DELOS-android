package com.limelight.shell.xbox

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale as scaled
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import com.limelight.R
import com.limelight.shell.platform.LocalConfiguration
import com.limelight.shell.platform.stringResource
import com.limelight.shell.screens.BlurredRoundRect
import com.limelight.shell.screens.PlayEffect
import com.limelight.shell.ui.Cue
import com.limelight.shell.ui.Figtree
import com.limelight.shell.ui.GameArt
import com.limelight.shell.ui.LocalAmbientMotion
import com.limelight.shell.ui.LocalDelosColors
import com.limelight.shell.ui.LocalReducedMotion
import com.limelight.shell.ui.LocalStage
import com.limelight.shell.ui.Motion
import com.limelight.shell.ui.PlaceholderArt
import com.limelight.shell.ui.Symbol
import com.limelight.shell.ui.Symbols
import com.limelight.shell.ui.TvLook
import com.limelight.shell.ui.Unbounded
import com.limelight.shell.ui.animateFocusScale
import com.limelight.shell.ui.animateLabelSlide
import com.limelight.shell.ui.focusEffects
import com.limelight.shell.ui.hsl
import com.limelight.shell.ui.px
import com.limelight.shell.ui.rememberEffectLoop
import com.limelight.shell.ui.rememberPressPulse
import com.limelight.shell.ui.stageUnit
import com.limelight.shell.ui.textResources
import com.limelight.shell.ui.tpx
import java.text.NumberFormat

/** A whole number with the app language's own grouping: 48 250. */
@Composable
internal fun groupedNumber(value: Int): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(value, locale) { NumberFormat.getIntegerInstance(locale).format(value) }
}

/** "11 h 20 min". */
@Composable
internal fun xboxTime(minutes: Int): String = stringResource(R.string.xbox_time, minutes / 60, minutes % 60)

/**
 * The Game Pass card of the XBOX start side (owner, 2026-12-27, the calm design; docs/DESIGN_SYSTEM.md, "Game Pass card"): the player with
 * his picture, plan and readings, the call to action and the covers of the games he played last, as one element that opens the library.
 * [player] null: still loading, the same surface with breathing bones and no focus. Nothing inside takes the focus; it wears Play's focus
 * effect with its own corners. [room] is its size ([XboxStartFit]), what stands in it comes from [GamePassCardFit].
 */
@Composable
internal fun GamePassCard(player: XboxPlayer?, room: GamePassCardFit.Room, modifier: Modifier, requester: FocusRequester?, onFocus: () -> Unit, onOpen: () -> Unit) {
    val c = GamePassCardFit
    val colors = LocalDelosColors.current
    val reduced = LocalReducedMotion.current
    var look by remember { mutableStateOf(false) }
    val pulse = rememberPressPulse()
    val scale = animateFocusScale(look, pulse.pressed, c.FOCUS_SCALE, focusMillis = Motion.ROW_FOCUS)
    val label = stringResource(R.string.xbox_card_label)
    val unsubscribed = player?.subscribed == false
    val covers = if (unsubscribed) emptyList() else player?.covers.orEmpty().take(COVERS)
    val own = remember { FocusRequester() }
    val focus = if (player == null) Modifier else Modifier
        .focusEffects(
            // The growth, the squeeze, the ring and the light are drawn below: a card this wide takes less of each
            onClick = onOpen, corner = c.RADIUS, focusScale = 1f, press = false, pressPulse = pulse, ring = null, glow = null, clickCue = Cue.OPEN,
            focusRequester = requester ?: own, onFocusChange = { if (it) onFocus() }, onLookChange = { look = it },
        )
        .clearAndSetSemantics { contentDescription = label; role = Role.Button; onClick { onOpen(); true } }
    Box(
        modifier.then(focus).size(room.width.px, room.height.px)
            .graphicsLayer {
                val s = scale.value * (1f - (1f - c.PRESS_SCALE) * pulse.amount)
                scaleX = s
                scaleY = s
            },
    ) {
        PlayEffect(look, look && LocalWindowInfo.current.isWindowFocused, reduced, corner = c.RADIUS)
        CardSurface(covers.firstOrNull()?.hue2 ?: if (player == null) LOADING_HUE else null, plain = unsubscribed, press = { pulse.amount })
        CardRing(look, reduced)
        if (player == null) LoadingParts(room) else CardParts(player, covers, room, look)
    }
}

private const val COVERS = 3
private const val LOADING_HUE = 110f

/** The focus ring, 4 px wide and 2 outside, with the card's corner: Play's shared ring drawn for a card. */
@Composable
private fun BoxScope.CardRing(shown: Boolean, reduced: Boolean) {
    val c = GamePassCardFit
    val k = stageUnit()
    val color = LocalDelosColors.current.accent
    val fade by androidx.compose.animation.core.animateFloatAsState(if (shown) 1f else 0f,
        if (reduced) androidx.compose.animation.core.snap() else tween(Motion.FADE, easing = Motion.Ease), label = "cardRing")
    Box(Modifier.matchParentSize().drawBehind {
        if (fade <= 0f) return@drawBehind
        val out = (c.RING_GAP + c.RING / 2f) * k
        drawRoundRect(color, Offset(-out, -out), Size(size.width + 2f * out, size.height + 2f * out), CornerRadius(c.RADIUS * k + out), Stroke(c.RING * k), alpha = fade)
    })
}

/**
 * The card's own light: green from the top left, the first cover's second colour ([hue]) from the bottom right, a fine edge and, in the dark
 * theme, a brighter line on top. [plain]: without a subscription the green is weaker and no cover gives a colour.
 */
@Composable
private fun BoxScope.CardSurface(hue: Float?, plain: Boolean, press: () -> Float) {
    val dark = LocalDelosColors.current.dark
    val k = stageUnit()
    val corner = GamePassCardFit.RADIUS
    Box(Modifier.matchParentSize().drawWithCache {
        val shadow = BlurredRoundRect()
        val body = Brush.verticalGradient(if (dark) listOf(Color(0xFF242C23), Color(0xFF151A14)) else listOf(Color.White, Color(0xFFEEF3EA)))
        val green = if (dark) Color(0xFF1B6A1A).copy(alpha = if (plain) .4f else .5f) else Color(0xFFB9E0A2).copy(alpha = .63f)
        val tint = hue?.let { if (dark) hsl(it, 60f, 40f, .34f) else hsl(it, 70f, 70f, .4f) }
        val top = Brush.verticalGradient(0f to Color.White.copy(alpha = .18f), .12f to Color.White.copy(alpha = .09f), 1f to Color.White.copy(alpha = .09f))
        val radius = CornerRadius(corner * k)
        onDrawBehind {
            // box-shadow 0 26 50 -30; none on a TV (BlurredRoundRect)
            shadow.draw(this, 30f * k, 56f * k, size.width - 30f * k, size.height - 4f * k, 4f * k,
                if (dark) Color.Black.copy(alpha = .87f) else Color(0xFF0D140C).copy(alpha = .5f), 25f * k)
            val shape = androidx.compose.ui.graphics.Path().apply {
                addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, radius))
            }
            drawPath(shape, body)
            drawContext.canvas.save()
            drawContext.canvas.clipPath(shape)
            ellipse(Offset.Zero, size.width * .6f, size.height * 1.9f, green, .7f)
            if (tint != null && !plain) ellipse(Offset(size.width, size.height), size.width * .48f, size.height * 2.1f, tint, .72f)
            val amount = press()
            if (amount > 0f) drawRect(Color.Black.copy(alpha = .2f * amount))
            drawContext.canvas.restore()
            val line = k.coerceAtLeast(1f)
            if (dark) drawRoundRect(top, Offset(line / 2f, line / 2f), Size(size.width - line, size.height - line), radius, style = Stroke(line))
            else drawRoundRect(Color(0xFF0D140C).copy(alpha = .12f), Offset(line / 2f, line / 2f), Size(size.width - line, size.height - line), radius, Stroke(line))
        }
    })
}

/** CSS `radial-gradient([rx] [ry] at [center], [color], transparent [end])`: a circle of light squeezed to an ellipse. */
private fun DrawScope.ellipse(center: Offset, rx: Float, ry: Float, color: Color, end: Float) {
    scaled(scaleX = 1f, scaleY = ry / rx, pivot = center) {
        drawRect(Brush.radialGradient(0f to color, end to color.copy(alpha = 0f), 1f to color.copy(alpha = 0f), center = center, radius = rx),
            topLeft = Offset(center.x - rx, center.y - rx), size = Size(2f * rx, 2f * rx))
    }
}

@Composable
private fun CardParts(player: XboxPlayer, covers: List<GameArt>, room: GamePassCardFit.Room, focused: Boolean) {
    val c = GamePassCardFit
    val colors = LocalDelosColors.current
    val res = textResources()
    val unsubscribed = player.subscribed == false
    val name = player.gamertag ?: stringResource(R.string.xbox_account)
    val plan = if (unsubscribed) stringResource(R.string.xbox_card_no_plan) else player.plan
    val score = player.gamerscore?.let { groupedNumber(it) }
    val games = player.games?.takeUnless { unsubscribed }
    val gamesLong = games?.let { res.getQuantityString(R.plurals.xbox_card_games_cloud, it, it) }
    val gamesShort = games?.let { res.getQuantityString(R.plurals.xbox_card_games, it, it) }
    val playtime = player.playtime?.takeUnless { unsubscribed }
    val hours = playtime?.let { stringResource(R.string.xbox_card_left, xboxTime(it.left)) }
    val go = stringResource(if (unsubscribed) R.string.xbox_card_more else if (player.played || covers.isEmpty()) R.string.xbox_card_open else R.string.xbox_card_choose)
    val nameStyle = TextStyle(color = colors.text, fontFamily = Unbounded, fontWeight = FontWeight.SemiBold, fontSize = 30.tpx, lineHeight = 1.2.em)
    val planStyle = TextStyle(color = colors.text2, fontFamily = Figtree, fontWeight = FontWeight.Medium, fontSize = 24.tpx, lineHeight = 1.25.em)
    val readingStyle = TextStyle(color = colors.text, fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 24.tpx, fontFeatureSettings = "tnum")
    val goStyle = TextStyle(color = colors.text, fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 26.tpx)
    val measurer = rememberTextMeasurer()
    val k = LocalStage.current.dpPerPx * LocalDensity.current.density
    val glyph = LocalStage.current.textPx(GLYPH) + c.READING_GAP
    fun width(text: String?, style: TextStyle) = if (text == null) 0f else measurer.measure(text, style, softWrap = false, maxLines = 1).size.width / k
    // Without a subscription a large quiet cloud stands where the covers would
    val cloudGlyph = room.inner * 1.17f
    val cloud = if (unsubscribed) cloudGlyph + c.GAP else 0f
    val fit = remember(player, plan, go, hours, gamesLong, room, k) {
        c.choose(GamePassCardFit.Texts(
            name = width(name, nameStyle), plan = width(plan, planStyle), go = width(go, goStyle) + 8f + GLYPH,
            score = if (score == null) 0f else width(score, readingStyle) + glyph, games = if (gamesLong == null) 0f else width(gamesLong, readingStyle) + glyph,
            gamesShort = if (gamesShort == null) 0f else width(gamesShort, readingStyle) + glyph, hours = width(hours, readingStyle),
        ), room, covers.size, cloud)
    }
    val inner = room.inner
    val slide by animateLabelSlide(focused, 6f, Motion.ROW_FOCUS)
    val action: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.px)) {
            BasicText(go, style = goStyle, maxLines = 1)
            Symbol(Symbols.CHEVRON_RIGHT, GLYPH.tpx, colors.accentText, modifier = Modifier.graphicsLayer { translationX = slide * k })
        }
    }
    Box(Modifier.size(room.width.px, room.height.px)) {
        if (unsubscribed) Box(Modifier.align(Alignment.CenterEnd).padding(end = room.pad.px)) {
            Symbol(Symbols.CLOUD, cloudGlyph.tpx, colors.accent.copy(alpha = .13f), filled = true)
        }
        Row(Modifier.fillMaxWidth().fillMaxHeight().padding(room.pad.px).padding(end = cloud.px), verticalAlignment = Alignment.CenterVertically) {
            PlayerPicture(player, inner)
            Box(Modifier.padding(start = c.GAP.px).weight(1f).fillMaxHeight()) {
            Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    if (room.oneLine) Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(c.NAME_GAP.px)) {
                        BasicText(name, Modifier.alignByBaseline().weight(1f, fill = false), style = nameStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (plan != null) BasicText(plan, Modifier.alignByBaseline(), style = planStyle, maxLines = 1, softWrap = false)
                    } else Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.px)) {
                        BasicText(name, style = nameStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (plan != null) BasicText(plan, style = planStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (fit.go == GamePassCardFit.Go.LINE) Box(Modifier.padding(start = c.GAP.px, top = 3.px)) { action() }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(c.GAP.px)) {
                    if (score != null) Reading(score, readingStyle) { ScoreMark() }
                    if (fit.games && gamesLong != null) Reading(if (fit.shortGames) gamesShort!! else gamesLong, readingStyle) { Symbol(Symbols.CLOUD, GLYPH.tpx, colors.accentText, filled = true) }
                    if (fit.hours && hours != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(c.BAR_GAP.px)) {
                        BasicText(hours, style = readingStyle, maxLines = 1, softWrap = false)
                        if (fit.bar > 0f) PlaytimeBar(playtime.share, Modifier.width(fit.bar.px))
                    }
                }
            }
                if (fit.go == GamePassCardFit.Go.OVER) Box(Modifier.align(Alignment.CenterEnd)) { action() }
            }
            if (fit.go == GamePassCardFit.Go.BESIDE) Box(Modifier.padding(start = c.GAP.px)) { action() }
            if (fit.covers > 0) Row(Modifier.padding(start = (c.GAP + if (fit.go != GamePassCardFit.Go.LINE) c.COVER_GAP else 0f).px), horizontalArrangement = Arrangement.spacedBy(c.COVER_GAP.px)) {
                covers.take(fit.covers).forEachIndexed { i, art -> CardCover(art, wide = fit.wide && i == 0, inner) }
            }
        }
    }
}

private const val GLYPH = 28f

@Composable
private fun Reading(text: String, style: TextStyle, mark: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(GamePassCardFit.READING_GAP.px)) {
        mark()
        BasicText(text, style = style, maxLines = 1, softWrap = false)
    }
}

/** Gamerscore's mark: a "G" on a small disc. */
@Composable
private fun ScoreMark() {
    val colors = LocalDelosColors.current
    Box(Modifier.size(LocalStage.current.textPx(GLYPH).px).clip(CircleShape).background(colors.accent), contentAlignment = Alignment.Center) {
        BasicText("G", style = TextStyle(color = colors.onAccent, fontFamily = Unbounded, fontWeight = FontWeight.Bold, fontSize = 17.tpx)) // l10n-ignore
    }
}

/** How much of the month's hours is left: the fill's green running into the progress colour. */
@Composable
internal fun PlaytimeBar(share: Float, modifier: Modifier = Modifier) {
    val colors = LocalDelosColors.current
    Box(modifier.height(8.px).clip(CircleShape).background(colors.text.copy(alpha = .16f))) {
        Box(Modifier.fillMaxWidth(share).height(8.px).clip(CircleShape).background(Brush.horizontalGradient(listOf(colors.fill, colors.progress))))
    }
}

/** The player's picture, or a person's outline where the account has none, in a circle [side] px across. */
@Composable
internal fun PlayerPicture(player: XboxPlayer?, side: Float) {
    val colors = LocalDelosColors.current
    val picture = player?.picture
    Box(Modifier.size(side.px).clip(CircleShape).background(colors.fill.copy(alpha = .4f)), contentAlignment = Alignment.Center) {
        if (picture == null) Symbol(Symbols.PERSON, (side / 2f).tpx, colors.accentText, filled = true)
        else Image(picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(side.px))
    }
}

@Composable
private fun CardCover(art: GameArt, wide: Boolean, inner: Float) {
    val c = GamePassCardFit
    val shape = RoundedCornerShape(c.COVER_RADIUS.px)
    val size = Modifier.size(c.cover(inner, wide).px, inner.px).clip(shape)
    val image = art.image
    if (image != null) Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = size)
    else PlaceholderArt(art.hue, art.hue2, art.icon, size, glyphSize = inner * if (wide) 1.17f else .72f, glyphRight = if (wide) inner * .08f else -inner * .1f,
        glyphTop = if (wide) .07f else .34f, glyphAlpha = .3f)
}

/** The card while the account is read: bones where the picture, the texts and the covers will stand, breathing together. */
@Composable
private fun LoadingParts(room: GamePassCardFit.Room) {
    val c = GamePassCardFit
    val inner = room.inner
    val breath: State<Float>? = if (LocalAmbientMotion.current) rememberEffectLoop(.55f, 1f, infiniteRepeatable(tween(BONES_MS, easing = Motion.EaseInOut), RepeatMode.Reverse)) else null
    val bone = LocalDelosColors.current.text.copy(alpha = .1f)
    val covers = if (room.width >= c.WIDTH) 3 else 2
    // Drawn on the bones themselves, so their breathing needs no layer
    @Composable fun Bone(modifier: Modifier, shape: androidx.compose.ui.graphics.Shape) = Box(modifier.clip(shape).drawBehind { drawRect(bone, alpha = breath?.value ?: 1f) })
    Row(Modifier.size(room.width.px, room.height.px).padding(room.pad.px), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(c.GAP.px)) {
        Bone(Modifier.size(inner.px), CircleShape)
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
            val line = RoundedCornerShape(8.px)
            Row(horizontalArrangement = Arrangement.spacedBy(c.NAME_GAP.px)) {
                Bone(Modifier.size(230.px, 34.px), line)
                if (room.oneLine) Bone(Modifier.size(230.px, 34.px), line)
            }
            if (!room.oneLine) Bone(Modifier.size(300.px, 24.px), line)
            Bone(Modifier.size(400.px, 26.px), line)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(c.COVER_GAP.px)) {
            repeat(covers) { i -> Bone(Modifier.size(c.cover(inner, i == 0 && covers == 3).px, inner.px), RoundedCornerShape(c.COVER_RADIUS.px)) }
        }
    }
}

/** One breath of the loading bones, there and back twice this. */
private const val BONES_MS = 2_600
