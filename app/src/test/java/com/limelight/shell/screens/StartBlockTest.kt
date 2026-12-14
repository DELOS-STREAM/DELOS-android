package com.limelight.shell.screens

import com.limelight.shell.ui.ScreenFooter
import com.limelight.shell.ui.ScreenHeader
import com.limelight.shell.ui.contentArea
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** docs/DESIGN_SYSTEM.md L10: the start screens never scroll; on 16:9 both tabs fit the 64/56 area as they always did. */
class StartBlockTest {
    private val area = contentArea(1080f, 1f, 0f, 0f, ScreenHeader.STATUS_BAR, ScreenFooter.HINT_BAR)

    @Test
    fun bothTabsFitTheContentAreaOnSixteenByNine() {
        // The PC and the PlayStation tab share the block (heading with its status line, circles, pill) and the notice's room
        for (tab in listOf("PC", "PlayStation")) {
            assertTrue(tab, StartBlock.fits(area))
            val top = StartBlock.top(area)
            assertTrue("$tab top $top", top >= area.top - .5f)
            assertTrue("$tab notice", top + StartBlock.REFERENCE_HEIGHT + StartBlock.NOTICE_ROOM <= area.stageHeight - area.bottom + .5f)
        }
    }

    @Test
    fun theSixteenByNineBlockStaysWhereItWas() {
        // The reference before the 64/56 area: heading top 148 (within half a pixel)
        assertEquals(148f, StartBlock.top(area), .5f)
    }
}
