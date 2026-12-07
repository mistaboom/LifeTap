package dev.boomgar.lifetap.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GameTest {
    private val game = Game.create()
    private val first = game.players[0]
    private val second = game.players[1]
    private val commander = first.commanders.single().id

    @Test
    fun setupAndResumePreserveAnActiveZeroLifeSeat() {
        val start = game.setStartingLife(20).start().dismissOpeningRoll()
        assertTrue(start.players.all { it.life == 20 })
        val zero = start.adjustLife(first.id, -20)
        assertEquals(4, zero.players.size)
        assertEquals(0, zero.players.first().life)
        val resumed = zero.edit().start()
        assertEquals(zero, resumed)
        assertEquals(1, resumed.adjustLife(first.id, 1).players.first().life)
        assertEquals(-10, resumed.adjustLife(first.id, -10).players.first().life)
        assertEquals(40, first.life)
    }

    @Test
    fun presetsChangeEverySeatAndLeaveEditedScoresAloneAtTheLimits() {
        var table = game.setStartingLife(20).adjustLife(first.id, -20)
        assertEquals(table, table.stepStartingLife(up = false))
        assertEquals(table, table.setStartingLife(20))
        for (value in listOf(25, 30, 40, 60)) {
            table = table.stepStartingLife(up = true)
            assertEquals(value, table.startingLife)
            assertTrue(table.players.all { it.life == value })
        }
        table = table.adjustLife(second.id, -8)
        assertEquals(table, table.stepStartingLife(up = true))
        for (value in listOf(40, 30, 25, 20)) {
            table = table.stepStartingLife(up = false)
            assertEquals(value, table.startingLife)
            assertTrue(table.players.all { it.life == value })
        }
        val playing = table.start()
        assertEquals(playing, playing.stepStartingLife(up = true))
    }

    @Test
    fun customStartingLifeFromAnOlderSaveStepsToTheNextPresetInEitherDirection() {
        val custom = Game.decode(game.setStartingLife(32).encode())
        assertEquals(40, custom.stepStartingLife(up = true).startingLife)
        assertEquals(30, custom.stepStartingLife(up = false).startingLife)
    }

    @Test
    fun changingPlayerCountUsesNewGeometryAndStableIdentities() {
        val four = game.dealDamage(commander, second.id, 7)
        val angles = listOf(20f, 90f, 161f, 230f, 310f)
        val five = four.addPlayer(1, angles)
        assertEquals(angles, five.angles)
        assertEquals(second.id, five.players[2].id)
        assertEquals(33, five.players[2].life)
        assertEquals(7, five.players.first().commanders.single().damage[second.id])
        val inserted = five.players[1]
        assertEquals(1, inserted.commanders.size)
        val replaced = five.removePlayer(inserted.id).addPlayer(1)
        assertNotEquals(inserted.id, replaced.players[1].id)
        assertNotEquals(inserted.commanders.first().id, replaced.players[1].commanders.first().id)
        val removed = replaced.removePlayer(second.id)
        assertTrue(removed.players.first().commanders.first().damage.isEmpty())
        assertTrue(removed.angles.isEmpty())
    }

    @Test
    fun freshSeatsFaceTheirTableEdgesAndUseAutomaticDividers() {
        val directions =
            listOf(
                listOf(180, 0),
                listOf(180, 270, 90),
                listOf(90, 270, 270, 90),
                listOf(180, 270, 270, 90, 90),
                listOf(180, 270, 270, 0, 90, 90),
            )
        directions.forEach { expected ->
            val fresh = Game.create(expected.size)
            assertTrue(fresh.angles.isEmpty())
            assertEquals(expected, fresh.players.map { it.rotation })
        }
    }

    @Test
    fun rosterChangesKeepManualChoicesAndReorientOnlyAutomaticSeats() {
        val pair =
            Game.create(2).update(1) {
                // Explicitly choosing even the current default should pin it.
                it.withRotation(180)
            }
        val three = Game.decode(pair.encode()).addPlayer(0)
        assertEquals(pair.players[0], three.players[1])
        assertEquals(listOf(180, 180, 90), three.players.map { it.rotation })
        val back = three.removePlayer(three.players.first().id)
        assertEquals(pair.players, back.players)
    }

    @Test
    fun olderSavesKeepCustomDividersAndNondefaultRotations() {
        val legacy =
            """{
            "players":[
                {"id":1,"color":0,"life":26,"rotation":270,"number":{"x":6.5},"tools":{"x":-8,"y":4}},
                {"id":2,"color":1,"life":31,"rotation":0}
            ],
            "angles":[270,90]
        }"""
        val restored = Game.decode(legacy)
        assertEquals(listOf(270f, 90f), restored.angles)
        assertEquals(listOf(26, 31), restored.players.map { it.life })
        assertFalse(restored.encode().contains("\"number\""))
        assertFalse(restored.encode().contains("\"tools\""))
        val three = restored.addPlayer(0)
        // The custom rotation now matches its seat default. It must stay fixed on the next change.
        assertEquals(
            270,
            Game.decode(three.encode())
                .removePlayer(three.players.first().id)
                .players
                .first()
                .rotation,
        )
        assertEquals(90, three.players.last().rotation)
    }

    @Test
    fun respectTableSizeLimits() {
        val small = Game.create(2)
        assertEquals(small, small.removePlayer(small.players.first().id))
        val large = Game.create(6)
        assertEquals(large, large.addPlayer(0))
        assertThrows(IllegalArgumentException::class.java) { Game.create(7) }
    }

    @Test
    fun partnersAreLocalAndRemovingLastCommanderIsGlobal() {
        val partners = game.addCommander(first.id).addCommander(first.id)
        assertEquals(listOf(3, 1, 1, 1), partners.players.map { it.commanders.size })
        val pair = partners.removeCommander(first.id, 1)
        assertEquals(2, pair.players.first().commanders.size)
        assertEquals(commander, pair.players.first().commanders.first().id)
        val off = pair.removeCommander(second.id, 0).addPlayer(0)
        assertTrue(off.players.all { it.commanders.isEmpty() })
        val on = off.addCommander(first.id)
        assertTrue(on.players.all { it.commanders.size == 1 })
        assertEquals(5, on.players.map { it.commanders.single().id }.distinct().size)
    }

    @Test
    fun damageAndTaxStayWithIndividualCommandersEvenAgainstTheirOwner() {
        val pair = game.addCommander(first.id)
        val partner = pair.players.first().commanders.last().id
        val result =
            pair
                .setCasts(partner, 2)
                .dealDamage(partner, first.id, 8)
                .dealDamage(partner, first.id, 3, subtractLife = false)
                .dealDamage(commander, first.id, 6)
                .dealDamage(partner, second.id, 5)
                .setDamage(partner, second.id, 4)
        val (one, two) = result.players.first().commanders
        assertEquals(mapOf(first.id to 6), one.damage)
        assertEquals(mapOf(first.id to 11, second.id to 4), two.damage)
        assertEquals(26, result.players.first().life)
        assertEquals(35, result.players[1].life)
        assertEquals(0, one.tax)
        assertEquals(4, two.tax)
        assertEquals(result, result.dealDamage(-1, first.id, 5))
    }

    @Test
    fun rematchPreservesSetupAndClearsGameValues() {
        val prior =
            game
                .setStartingLife(30)
                .setCasts(commander, 3)
                .dealDamage(commander, second.id, 11)
                .setCounter(first.id, "Poison", 5)
                .setCounter(first.id, "Energy", 4)
                .setCounter(first.id, "Energy", null)
                .update(first.id) { it.withRotation(45) }
                .start()
        val fresh = prior.newGame()
        assertTrue(fresh.playing)
        assertTrue(fresh.players.all { it.life == 30 })
        assertEquals(45, fresh.players.first().rotation)
        assertEquals(mapOf("Poison" to 0), fresh.players.first().counters)
        assertEquals(Commander(commander), fresh.players.first().commanders.single())
        assertFalse(fresh.edit().playing)
    }

    @Test
    fun serializationPreservesLayoutAndStableNextIdAcrossRestart() {
        val original =
            game
                .update(first.id) { it.withRotation(315) }
                .setCasts(commander, 2)
                .dealDamage(commander, second.id, 5)
                .setCounter(second.id, "Custom / 特殊", 17)
                .addCommander(first.id)
                .removeCommander(first.id, 1)
                .start()
        val restored = Game.decode(original.encode())
        assertEquals(original, restored)
        assertEquals(original.addPlayer(2), restored.addPlayer(2))
        assertThrows(IllegalArgumentException::class.java) {
            Game.decode(original.copy(angles = listOf(1f)).encode())
        }
    }
}
