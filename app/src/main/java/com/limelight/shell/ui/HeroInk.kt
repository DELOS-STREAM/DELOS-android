package com.limelight.shell.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.luminance

/** The game background that is shown right now and at which opacity (0 to 1); null where none is. */
class ShownHero(val key: String, val opacity: Float)

/** What the interface over the game background follows ([overHero]); null where there is none. */
val LocalShownHero = androidx.compose.runtime.staticCompositionLocalOf<() -> ShownHero?> { { null } }

/** Which ink stands over the picture, kept while the next picture is measured. */
private class InkChoice { var other = false; var ink: androidx.compose.ui.graphics.Color? = null }

/**
 * These colors for signs that stand on the game background itself, in the stage's rectangle [left]…[right] × [top]…[bottom] (stage px): where
 * the theme's text would melt into the picture there, texts and icons take the opposite ink in the picture's own hue ([Legibility.otherInk];
 * owner, 2026-12-30), and glide between the two as the picture changes.
 */
@Composable
internal fun DelosColors.overHero(left: Float, top: Float, right: Float, bottom: Float): DelosColors {
    val stage = LocalStage.current
    val hero = LocalShownHero.current()
    val choice = remember(dark) { InkChoice() }
    val luma = hero?.let { HeroBitmaps.luma(it.key) }
    if (hero == null) choice.other = false
    else if (luma != null) {
        val area = HeroArea.of(stage)
        // The hero area is the stage with a margin round it, centred on it
        val dx = (area.width - stage.stageWidth) / 2f
        val dy = (area.height - stage.stageHeight) / 2f
        val l = (left + dx) / area.width; val t = (top + dy) / area.height; val r = (right + dx) / area.width; val b = (bottom + dy) / area.height
        val behind = luma.over(l, t, r, b, under = bg.luminance(), opacity = hero.opacity)
        choice.other = Legibility.givesWay(text, behind, choice.other)
        if (choice.other) choice.ink = luma.color(l, t, r, b)?.let { Legibility.otherInk(it, behind, dark) }
    }
    val to = choice.ink?.takeIf { choice.other } ?: text
    val ink by animateColorAsState(to, if (TvLook.on || LocalReducedMotion.current) snap() else tween(INK_MS, easing = Motion.Ease), label = "heroInk")
    return if (ink == text) this else copy(text = ink, text2 = ink, text3 = ink)
}

/** As long as one game background takes to give way to the next, about. */
private const val INK_MS = 600
