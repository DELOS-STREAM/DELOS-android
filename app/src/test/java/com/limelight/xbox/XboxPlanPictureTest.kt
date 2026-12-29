package com.limelight.xbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Every plan the library can name has its picture, and one it cannot name has none. */
class XboxPlanPictureTest {
    private fun of(code: String) = XboxPlanPicture.of(XboxLiveLibrary.plan(setOf(code)))

    @Test fun onlyUltimateGetsMoreThanFullHd() {
        assertEquals(XboxPlanPicture(1440, 30), of("XGPULTIMATE"))
        for (code in listOf("XGPPREMIUM", "XGPSTANDARD", "XGPESSENTIAL", "XGPCORE", "XGPSTARTER")) assertEquals(code, XboxPlanPicture(1080, 12), of(code))
    }

    @Test fun aPlanThatIsNotKnownPromisesNothing() {
        assertNull(XboxPlanPicture.of(null))
        assertNull(of("SOMETHINGNEW"))
    }
}
