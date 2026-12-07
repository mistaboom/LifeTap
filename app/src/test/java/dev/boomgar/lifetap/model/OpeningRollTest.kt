package dev.boomgar.lifetap.model

import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class OpeningRollTest {
    @Test
    fun visibilitySurvivesRestoreAndDismissalOnlyChangesVisibility() {
        val setup = Game.create()
        assertFalse(setup.showOpeningRoll)
        val shown = Game.decode(setup.start().encode())
        assertTrue(shown.showOpeningRoll)
        val dismissed = shown.dismissOpeningRoll()
        assertEquals(shown.copy(showOpeningRoll = false), dismissed)
        assertSame(dismissed, dismissed.dismissOpeningRoll())
        assertFalse(Game.decode(dismissed.encode()).showOpeningRoll)
    }

    @Test
    fun savedRollFromBeforeVisibilityWasTrackedIsAlreadyDismissed() {
        val old =
            Game.decode(
                """{"players":[{"id":1,"color":0,"life":40},{"id":2,"color":1,"life":40}],"angles":[],"playing":true,"openingRoll":{"1":8,"2":12},"openingRollNumber":1}"""
            )
        assertFalse(old.showOpeningRoll)
        assertEquals(2, old.openingWinnerId)
        assertFalse(old.edit().start().showOpeningRoll)
    }

    @Test
    fun everyTableSizeGetsDistinctFacesAndEachSeatCanWin() {
        val random = Random(743)
        for (count in Game.MIN_PLAYERS..Game.MAX_PLAYERS) {
            val setup = Game.create(count)
            val ids = setup.players.map { it.id }.toSet()
            val winners = mutableSetOf<Int>()
            repeat(200) {
                val game = setup.start(random)
                assertEquals(ids, game.openingRoll.keys)
                val faces = game.openingRoll.values
                assertTrue(faces.all { it in 1..20 })
                assertEquals(count, faces.distinct().size)
                val winner = requireNotNull(game.openingWinnerId)
                assertEquals(faces.max(), game.openingRoll[winner])
                winners.add(winner)
            }
            assertEquals(ids, winners)
        }
        assertEquals((1..20).toSet(), rollDistinct((21..40).toList(), random).values.toSet())
        assertThrows(IllegalArgumentException::class.java) { rollDistinct(listOf(1, 1)) }
        assertThrows(IllegalArgumentException::class.java) { rollDistinct((1..21).toList()) }
    }

    @Test
    fun saveAndLayoutEditsPreserveTheRollUntilTheRosterChanges() {
        val game = Game.create(3).start(Random(5))
        val edited = Game.decode(game.edit().encode()).update(1) { it.withRotation(90) }
        assertFalse(edited.showOpeningRoll)
        val resumed = edited.start(Random(12))
        assertFalse(resumed.showOpeningRoll)
        assertEquals(game.openingRoll, resumed.openingRoll)
        assertEquals(game.openingRollNumber, resumed.openingRollNumber)
        assertEquals(game.openingWinnerId, resumed.openingWinnerId)
        for (changed in listOf(game.removePlayer(1), game.addPlayer(0))) {
            assertFalse(changed.showOpeningRoll)
            assertTrue(changed.openingRoll.isEmpty())
            assertNull(changed.openingWinnerId)
            val next = changed.start()
            assertTrue(next.showOpeningRoll)
            assertEquals(changed.players.map { it.id }.toSet(), next.openingRoll.keys)
            assertEquals(game.openingRollNumber + 1, next.openingRollNumber)
        }
    }

    @Test
    fun identicalRematchFacesStillIdentifyANewRoll() {
        val first = Game.create().start(Random(42))
        val reset = first.newGame()
        assertTrue(reset.openingRoll.isEmpty())
        assertFalse(reset.showOpeningRoll)
        val next = reset.start(Random(42))
        assertTrue(next.showOpeningRoll)
        assertEquals(first.openingRoll, next.openingRoll)
        assertNotSame(first.openingRoll, next.openingRoll)
        assertNotEquals(first.openingRollNumber, next.openingRollNumber)
        assertEquals(next, Game.decode(next.encode()))
    }

    @Test
    fun oldActiveGamesRestoreWithoutInventingAnOutcome() {
        val old =
            Game.decode(
                """{"players":[{"id":5,"color":0,"life":12},{"id":8,"color":1,"life":-1}],"angles":[],"playing":true}"""
            )
        assertTrue(old.playing)
        assertTrue(old.openingRoll.isEmpty())
        assertEquals(0L, old.openingRollNumber)
        assertNull(old.openingWinnerId)
        assertEquals(setOf(5, 8), old.newGame().start().openingRoll.keys)
    }
}
