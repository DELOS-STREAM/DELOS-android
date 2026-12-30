package com.limelight.shell.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Glass by size (G1): what a glass surface draws where, and its fills. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlassLookTest {
    @Test fun aTvNeverDrawsLiveGlassEvenWithASource() {
        assertEquals(GlassLook.PLATE, glassLook(tv = true, hasSource = true, live = true))
        assertEquals(GlassLook.PLATE, glassLook(tv = true, hasSource = false, live = false))
    }

    @Test fun withoutASourceTheTintStaysAsItIsNeverGlassInGlass() {
        assertEquals(GlassLook.TINT, glassLook(tv = false, hasSource = false, live = true))
        assertEquals(GlassLook.TINT, glassLook(tv = false, hasSource = false, live = false))
    }

    @Test fun aSourceWithoutLiveEffectsGetsTheDenserTintElseGlass() {
        assertEquals(GlassLook.DENSE, glassLook(tv = false, hasSource = true, live = false))
        assertEquals(GlassLook.GLASS, glassLook(tv = false, hasSource = true, live = true))
    }

    @Test fun theDenserTintIs35PointsDenserButNeverOpaque() {
        assertEquals(.6f, denseTint(Color.Black.copy(alpha = .25f)).alpha, .005f)
        assertEquals(.92f, denseTint(Color.Black.copy(alpha = .8f)).alpha, .005f)
        assertEquals(.92f, denseTint(Color.Black).alpha, .005f)
    }

    @Test fun everyGlassGetsTheSameLightTint() {
        val tint = Color(10, 20, 40).copy(alpha = .8f)
        // One share for every role, never a covering tint (owner, 2026-12-19)
        GlassRole.entries.forEach { assertEquals(.8f * GLASS_TINT_SHARE, it.overTint(tint).alpha, .005f) }
        assertEquals(.5f, GLASS_TINT_SHARE, 0f)
        // Only the alpha changes: the glass keeps the surface's colour
        assertEquals(tint.copy(alpha = 1f), GlassRole.PANEL.overTint(tint).copy(alpha = 1f))
    }

    @Test fun aGlassEdgeLineKeepsItsShareOfTheGlassOnEveryDensity() {
        // The Odin (369 dpi, one stage px a pixel): 2.3 stage px is its approved 1 dp
        val odin = Density(369f / 160f)
        assertEquals(odin.density, odin.glassLinePx(2.3f, 1f / odin.density), .01f)
        // The Steam Deck (density 1, 1280 px wide): the same 2.3 stage px, a pixel and a half, not the one pixel 1 dp gave
        val deck = Density(1f)
        val deckDpPerPx = 1280f / 1920f
        assertEquals(2.3f * deckDpPerPx, deck.glassLinePx(2.3f, deckDpPerPx), .001f)
        // A small window: never thinner than a pixel and a half
        assertEquals(1.5f, deck.glassLinePx(2.3f, .4f), 0f)
    }

    @Test fun aDarkPaletteTintIsLiftedInItsOwnHueALightOneStaysAsItIs() {
        // The iPad calibration: a dark navy surface over Haze glass is laid lighter and quieter, same hue and share
        val dark = hsl(222f, 20f, 14f, .72f)
        val over = GlassRole.CONTROL.paletteOverTint(dark)
        assertEquals(.72f * GLASS_TINT_SHARE, over.alpha, .005f)
        val up = lifted(dark, GLASS_LIFT_SMALL).copy(alpha = 1f)
        val expected = hsl(222f, 20f * GLASS_LIFT_SATURATION, GLASS_LIFT_SMALL * 100f)
        assertEquals(expected.red, up.red, .01f)
        assertEquals(expected.blue, up.blue, .01f)
        assertEquals(up, over.copy(alpha = 1f))
        // A light theme's surface is lighter than any lift and keeps its colour
        val light = hsl(222f, 60f, 99f, .74f)
        assertEquals(light.copy(alpha = 1f), GlassRole.PANEL.paletteOverTint(light).copy(alpha = 1f))
        // A grey keeps no hue
        val grey = lifted(Color(30, 30, 30), .5f)
        assertEquals(grey.red, grey.blue, .005f)
    }

    /** The iPad's rule (owner, 2026-12-30): a small regular glass is nearly sharp, a window and the side menu blur what they stand over. */
    @Test fun regularGlassBlursBySizeAloneAndNeverLessForALargerOne() {
        assertEquals("the sides rise", PANEL_BLUR.map { it.first }, PANEL_BLUR.map { it.first }.distinct().sorted())
        assertEquals("so does the blur", PANEL_BLUR.map { it.second }, PANEL_BLUR.map { it.second }.distinct().sorted())
        // A pill's height is as clear as the smallest point says
        assertTrue(PANEL_BLUR.first().first >= PILL_HEIGHT && PANEL_BLUR.first().second < 1f)
        // Every window, the side menu and the help panel are past the last point on their shorter side: one blur, that does not change as they grow
        for (side in listOf(SIDE_MENU_WIDTH, 760f, 520f)) assertTrue("$side", side >= PANEL_BLUR.last().first)
    }

    /**
     * Texts read on a dark window's glass in every palette, over a white picture dimmed by the scrim the glass sees; Haze's own tone, which darkens
     * it further, is left out. A light theme's glass is lightened by that tone (.56 of luminance measured over a black picture, .22 without it), so
     * only a rendered picture says how it reads.
     */
    @Test fun textsReadOnADarkWindowOverAWhitePicture() {
        for (side in com.limelight.shell.side.PlatformSide.entries) for (palette in com.limelight.shell.settings.Palette.entries) {
            val c = side.colors(com.limelight.shell.settings.Appearance(dark = true, palette = palette), null)
            val under = GlassRole.PANEL.paletteOverTint(c.surface3).compositeOver(c.scrim.compositeOver(Color.White)).luminance()
            val contrast = Legibility.contrast(c.text.luminance(), under)
            assertTrue("$side $palette: $contrast", contrast >= Legibility.MIN_CONTRAST)
        }
    }
}
