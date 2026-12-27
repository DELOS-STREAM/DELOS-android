package com.limelight.shell.xbox

import com.limelight.shell.xbox.GamePassCardFit.Go
import com.limelight.shell.xbox.GamePassCardFit.Room
import com.limelight.shell.xbox.GamePassCardFit.Texts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GamePassCardFitTest {
    private val f = GamePassCardFit
    private val texts = Texts(name = 240f, plan = 220f, go = 240f, score = 118f, games = 210f, gamesShort = 110f, hours = 205f)

    @Test fun theWideCardShowsEverything() {
        val fit = f.choose(texts, Room(f.WIDTH, f.HEIGHT), 3)
        assertEquals(3, fit.covers)
        assertTrue(fit.wide && fit.games && fit.hours && !fit.shortGames && fit.bar > 0f)
    }

    @Test fun whatIsChosenFitsAndGivesWayInOrder() {
        for (height in listOf(f.HEIGHT, f.HEIGHT_SMALL, f.LOW)) {
            val fits = (f.WIDTH_LOW.toInt() downTo 880).map { Room(it.toFloat(), height) }.map { it to f.choose(texts, it, 3) }
            for ((room, fit) in fits) assertTrue("$room $fit", f.width(fit, texts, room) <= room.width - 2f * room.pad)
            fits.map { it.second }.zipWithNext { more, less ->
                assertTrue(less.covers <= more.covers)
                assertTrue(more.wide || !less.wide)
                assertTrue(more.hours || !less.hours)
            }
        }
    }

    @Test fun theReadingsPassUnderTheCallToActionOnlyInATallCard() {
        // One line of name and plan leaves no line free under a centred text
        assertFalse((700..1560).any { f.choose(texts, Room(it.toFloat(), f.LOW), 3).go == Go.OVER })
        assertTrue((700..1480).any { f.choose(texts, Room(it.toFloat(), f.HEIGHT), 3).go == Go.OVER })
    }

    @Test fun aCardWithoutCoversOrReadingsNeedsNoRoomForThem() {
        val bare = Texts(name = 240f, plan = 0f, go = 240f, score = 0f, games = 0f, gamesShort = 0f, hours = 0f)
        val room = Room(700f, f.HEIGHT)
        val fit = f.choose(bare, room, 0)
        assertEquals(0, fit.covers)
        assertEquals(room.inner + f.GAP + 240f + f.GAP + 240f, f.width(fit, bare, room), .01f)
    }
}
