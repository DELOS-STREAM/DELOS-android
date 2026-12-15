package com.limelight.shell.ps

import com.limelight.shell.ui.FocusSpacing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The PlayStation screens' pills keep the focus air (docs/DESIGN_SYSTEM.md L11) however long a translation makes them. */
class PsPillsTest {
    private val pill = FocusSpacing.PILL

    @Test
    fun theSignInPillsKeepTheFocusAirForLongTranslations() {
        // From a short English "Sign in" (about 220 px) to a long label at 130 % (900 px): the focused pill, either of the two, keeps 24
        // px from the other one at rest and 8 px from it while the focus moves across
        var widest = 150f
        while (widest <= 900f) {
            val gap = PsPills.signInGap(widest)
            var focused = 150f
            while (focused <= widest) {
                assertTrue("widest $widest focused $focused", pill.air(focused, gap) >= FocusSpacing.AIR - EPSILON)
                focused += 50f
            }
            assertTrue("widest $widest clear", gap >= 2f * pill.reach(widest) + FocusSpacing.CLEAR - EPSILON)
            widest += 10f
        }
    }

    @Test
    fun theSignInGapIsTheDesignsWhereThatHoldsAndGrowsWithTheWiderPill() {
        // Before the pills are measured, and up to an 84 px pill (reach 12), the design's 36
        assertEquals(PsPills.SIGN_IN_GAP, PsPills.signInGap(0f), EPSILON)
        assertEquals(PsPills.SIGN_IN_GAP, PsPills.signInGap(80f), EPSILON)
        // A 200 px pill already needs more: 16.64 reach on both sides and 8
        assertEquals(41.28f, PsPills.signInGap(200f), EPSILON)
        // A 400 px pill reaches 24.64: twice that and the clear space
        assertEquals(57.28f, PsPills.signInGap(400f), EPSILON)
        assertTrue(PsPills.signInGap(600f) > PsPills.signInGap(400f))
    }

    @Test
    fun thePairedRowWidensItsGapForTheWiderPill() {
        // Play now / Back to start: the FocusRow's gap for the wider pill, never the bare 18 that let a focused pill touch the other
        for (widest in listOf(180f, 260f, 400f, 700f)) {
            val gap = maxOf(PsPills.DONE_GAP, pill.minGap(widest))
            assertTrue("widest $widest", gap > PsPills.DONE_GAP)
            assertTrue("widest $widest air", pill.air(widest, gap) >= FocusSpacing.AIR - EPSILON)
        }
    }

    private companion object {
        const val EPSILON = .01f
    }
}
