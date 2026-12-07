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
    fun savingAndReopeningPreserveAnActiveZeroLifeSeat() {
        val start = game.setStartingLife(20).start().dismissOpeningRoll()
        assertTrue(start.players.all { it.life == 20 })
        val zero = start.adjustLife(first.id, -20)
        assertEquals(4, zero.players.size)
        assertEquals(0, zero.players.first().life)
        val resumed = Game.decode(zero.encode())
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
        val four =
            game.copy(angles = listOf(10f, 90f, 180f, 270f)).dealDamage(commander, second.id, 7)
        val five = four.addPlayer()
        assertTrue(five.angles.isEmpty())
        assertEquals(four.players.map { it.id }, five.players.dropLast(1).map { it.id })
        assertEquals(33, five.players[1].life)
        assertEquals(7, five.players.first().commanders.single().damage[second.id])
        val added = five.players.last()
        assertEquals(1, added.commanders.size)
        val removed =
            five
                .copy(angles = listOf(0f, 65f, 145f, 240f, 300f))
                .dealDamage(commander, added.id, 4)
                .removePlayer()
        assertTrue(removed.angles.isEmpty())
        assertEquals(four.players, removed.players)
        val replaced = removed.addPlayer().players.last()
        assertNotEquals(added.id, replaced.id)
        assertNotEquals(added.commanders.first().id, replaced.commanders.first().id)
    }

    private fun legacyPalette(table: Game) =
        table.copy(
            players =
                table.players.mapIndexed { i, p -> p.copy(color = (i + 3) % Game.MAX_PLAYERS) }
        )

    @Test
    fun oldPaletteOrderSurvivesActivePlayAndNormalizesOnEnteringSetup() {
        val layout = game.addCommander(first.id).setCounter(second.id, "Poison", 1)
        assertEquals(layout, Game.decode(legacyPalette(layout).encode()))
        val active = legacyPalette(layout.start().dismissOpeningRoll().adjustLife(first.id, -5))
        val restored = Game.decode(active.encode())
        assertEquals(active, restored)
        assertEquals(layout.players, restored.edit().players)
        assertEquals(
            active.players.map { it.color },
            restored.newGame().start().players.map { it.color },
        )
    }

    @Test
    fun resizingAlwaysUsesTheFirstPaletteSlotsIncludingOnOlderTables() {
        val layout = game.addCommander(first.id).setCounter(second.id, "Poison", 1)
        val legacy = legacyPalette(layout)
        assertEquals(layout.addPlayer(), legacy.addPlayer())
        assertEquals(layout.removePlayer(), legacy.removePlayer())
        var table = legacy
        repeat(table.players.size - Game.MIN_PLAYERS) {
            table = table.removePlayer()
            assertEquals(table.players.indices.toList(), table.players.map { it.color })
        }
        repeat(Game.MAX_PLAYERS - Game.MIN_PLAYERS) {
            table = table.addPlayer()
            assertEquals(table.players.indices.toList(), table.players.map { it.color })
        }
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
        val three = Game.decode(pair.encode()).addPlayer()
        assertEquals(pair.players[0], three.players[0])
        assertEquals(listOf(180, 270, 90), three.players.map { it.rotation })
        assertEquals(180, three.addPlayer().players.first().rotation)
        val back = three.removePlayer()
        assertEquals(pair.players, back.players)
    }

    @Test
    fun olderSavesKeepCustomDividersAndNondefaultRotations() {
        val legacy =
            """{
            "players":[
                {"id":1,"color":0,"life":26,"rotation":270,"number":{"x":6.5},"tools":{"x":-8,"y":4}},
                {"id":2,"color":1,"life":31,"rotation":270}
            ],
            "angles":[270,90]
        }"""
        val restored = Game.decode(legacy)
        assertEquals(listOf(270f, 90f), restored.angles)
        assertEquals(listOf(26, 31), restored.players.map { it.life })
        assertFalse(restored.encode().contains("\"number\""))
        assertFalse(restored.encode().contains("\"tools\""))
        val three = restored.addPlayer()
        // The custom rotation now matches its seat default. It must stay fixed on the next change.
        assertEquals(
            270,
            Game.decode(three.encode()).removePlayer().players.last().rotation,
        )
        assertEquals(90, three.players.last().rotation)
    }

    @Test
    fun respectTableSizeLimits() {
        val small = Game.create(2)
        assertEquals(small, small.removePlayer())
        val large = Game.create(6)
        assertEquals(large, large.addPlayer())
        assertThrows(IllegalArgumentException::class.java) { Game.create(7) }
    }

    @Test
    fun partnersAreLocalAndRemovingLastCommanderIsGlobal() {
        val pair = game.addCommander(first.id)
        assertEquals(listOf(2, 1, 1, 1), pair.players.map { it.commanders.size })
        assertEquals(pair, pair.addCommander(first.id))
        val single = pair.removeCommander(first.id, 1)
        assertEquals(listOf(commander), single.players.first().commanders.map { it.id })
        assertEquals(2, single.addCommander(first.id).players.first().commanders.size)
        val off = single.removeCommander(second.id, 0).addPlayer()
        assertTrue(off.players.all { it.commanders.isEmpty() })
        val on = off.addCommander(first.id)
        assertTrue(on.players.all { it.commanders.size == 1 })
        assertEquals(5, on.players.map { it.commanders.single().id }.distinct().size)
    }

    @Test
    fun olderSavesRetainTheFirstPairTheirHistoryAndCurrentLife() {
        val legacy =
            """{
            "players":[
                {"id":1,"color":0,"life":40,"commanders":[
                    {"id":3,"casts":1,"damage":{"2":4}},
                    {"id":5,"casts":2,"damage":{"2":6}},
                    {"id":6,"casts":3,"damage":{"2":8}}]},
                {"id":2,"color":1,"life":22,"commanders":[{"id":4}]}
            ],"angles":[],"playing":true,"nextId":7
        }"""
        val restored = Game.decode(legacy)
        assertEquals(
            listOf(Commander(3, 1, mapOf(2 to 4)), Commander(5, 2, mapOf(2 to 6))),
            restored.players.first().commanders,
        )
        assertEquals(22, restored.players.last().life)
        assertEquals(restored, Game.decode(restored.encode()))
        assertEquals(restored, restored.addCommander(1))
        assertEquals(7, restored.edit().addCommander(2).players.last().commanders.last().id)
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
    fun editingRestoresTheConfiguredBoardEvenAfterSavingOrRestarting() {
        val setup =
            game
                .copy(angles = listOf(10f, 90f, 180f, 270f))
                .setStartingLife(30)
                .addCommander(first.id)
                .setCounter(first.id, "Energy", 2)
                .setCounter(first.id, "Poison", 0)
                .update(first.id) { it.withRotation(75).copy(pinned = "Poison") }
        val played =
            setup
                .start()
                .dismissOpeningRoll()
                .adjustLife(first.id, -12)
                .setCasts(commander, 3)
                .dealDamage(commander, second.id, 7)
                .setCounter(first.id, "Poison", null)
                .setCounter(first.id, "Energy", 9)
                .setCounter(second.id, "Treasure", 4)
                .update(second.id) { it.copy(pinned = "Treasure") }
        for (match in listOf(played, played.newGame().start())) {
            val edited = Game.decode(match.encode()).edit()
            assertEquals(setup.copy(openingRollNumber = match.openingRollNumber), edited)
            val changed = edited.setCounter(first.id, "Energy", 1)
            assertEquals(changed.players, changed.start().edit().players)
        }
    }

    @Test
    fun adjustingCountersKeepsTheirOrderAndOnlyChangesTheSelectedSeat() {
        val custom = "🌙 Night"
        val added =
            game
                .adjustCounter(first.id, custom, 1)
                .adjustCounter(first.id, "Poison", 1)
                .adjustCounter(first.id, "Energy", 1)
        assertEquals(1, added.players.first().counters["Poison"])
        val restored = Game.decode(added.encode()).adjustCounter(first.id, custom, 2)
        assertEquals(
            listOf(custom, "Poison", "Energy"),
            restored.players.first().counters.keys.toList(),
        )
        assertEquals(3, restored.players.first().counters[custom])
        assertEquals(game.players.drop(1), restored.players.drop(1))
        assertEquals(first.life, restored.players.first().life)
        val removed = restored.adjustCounter(first.id, "Poison", -1)
        assertEquals(listOf(custom, "Energy"), removed.players.first().counters.keys.toList())
    }

    @Test
    fun counterChangesCannotOverflowOrCreateNegativeValues() {
        val full = game.adjustCounter(first.id, "Poison", Int.MAX_VALUE)
        assertEquals(Int.MAX_VALUE, full.players.first().counters["Poison"])
        assertEquals(full, full.adjustCounter(first.id, "Poison", 10))
        assertEquals(game, full.adjustCounter(first.id, "Poison", Int.MIN_VALUE))
        assertEquals(game, game.adjustCounter(first.id, "Poison", -1))
        assertEquals(game, game.adjustCounter(first.id, "Poison", 0))
        assertEquals(game, game.adjustCounter(first.id, " ", 1))
        assertEquals(game, game.adjustCounter(-1, "Poison", 1))
    }

    @Test
    fun removingALegacyCounterClearsItsPinAndEditingRestoresItsSetupValue() {
        val setup =
            game.setCounter(first.id, "Custom", 1).update(first.id) { it.copy(pinned = "Custom") }
        val played =
            Game.decode(setup.start().encode())
                .adjustCounter(first.id, "Custom", -1)
                .adjustCounter(first.id, "Energy", 2)
        assertEquals(null, played.players.first().pinned)
        assertEquals(mapOf("Energy" to 2), played.players.first().counters)
        val restarted = played.newGame()
        assertEquals(mapOf("Energy" to 0), restarted.players.first().counters)
        assertTrue(
            restarted.adjustCounter(first.id, "Energy", -1).players.first().counters.isEmpty()
        )
        assertEquals(setup.players, Game.decode(restarted.encode()).edit().players)
    }

    @Test
    fun oldSavesKeepCounterChoicesAtZeroWhenEditing() {
        val old =
            Game.decode(
                """{"players":[{"id":1,"color":0,"life":7,"counters":{"Poison":3},"pinned":"Poison"},{"id":2,"color":1,"life":35}],"angles":[],"playing":true}"""
            )
        val edited = old.edit()
        assertEquals(mapOf("Poison" to 0), edited.players.first().counters)
        assertEquals("Poison", edited.players.first().pinned)
        assertEquals(40, edited.players.first().life)
    }

    @Test
    fun directDamageCorrectionsClampAtBothEndsAndLeaveLifeUntouched() {
        val nearLimit = game.setDamage(commander, second.id, Int.MAX_VALUE - 1)
        val limit = nearLimit.adjustDamage(commander, second.id, 10)
        assertEquals(game.setDamage(commander, second.id, Int.MAX_VALUE), limit)
        assertEquals(game, limit.adjustDamage(commander, second.id, Int.MIN_VALUE))
        assertEquals(game, game.adjustDamage(commander, second.id, -10))
        assertEquals(game, game.adjustDamage(-1, second.id, 1))
        assertEquals(game, game.adjustDamage(commander, -1, 1))
    }

    @Test
    fun commanderLifeChangesFollowOnePartnerAndOneRecipientAtATime() {
        val pair = game.addCommander(first.id).start().dismissOpeningRoll()
        val partner = pair.players.first().commanders.last().id
        val third = pair.players[2].id
        val prior =
            pair
                .adjustCommanderLife(commander, second.id, -5)
                .adjustCommanderLife(partner, third, -2)
        val dealt =
            prior
                .adjustCommanderLife(partner, second.id, -10)
                .adjustCommanderLife(partner, second.id, 1)
        assertEquals(26, dealt.players[1].life)
        assertEquals(38, dealt.players[2].life)
        val (one, two) = dealt.players.first().commanders
        assertEquals(mapOf(second.id to 5), one.damage)
        assertEquals(mapOf(second.id to 9, third to 2), two.damage)
        assertEquals(prior, dealt.adjustCommanderLife(partner, second.id, 10))
        assertEquals(prior, prior.adjustCommanderLife(partner, second.id, 1))
        assertEquals(prior, prior.adjustCommanderLife(partner, first.id, -1))
        assertEquals(prior, prior.adjustCommanderLife(-1, second.id, -1))
        assertEquals(prior, prior.adjustCommanderLife(partner, -1, -1))
    }

    @Test
    fun commanderLifeChangesRespectBothBoundsWithoutDesynchronizingDamage() {
        fun withLife(life: Int) = game.update(second.id) { it.copy(life = life) }
        val low = withLife(Int.MIN_VALUE + 2).adjustCommanderLife(commander, second.id, -10)
        assertEquals(Int.MIN_VALUE, low.players[1].life)
        assertEquals(2, low.players.first().commanders.single().damage[second.id])
        val high =
            withLife(Int.MAX_VALUE - 1)
                .setDamage(commander, second.id, 5)
                .adjustCommanderLife(commander, second.id, 10)
        assertEquals(Int.MAX_VALUE, high.players[1].life)
        assertEquals(4, high.players.first().commanders.single().damage[second.id])
        val maxDamage =
            game
                .setDamage(commander, second.id, Int.MAX_VALUE - 1)
                .adjustCommanderLife(commander, second.id, Int.MIN_VALUE)
        assertEquals(39, maxDamage.players[1].life)
        assertEquals(Int.MAX_VALUE, maxDamage.players.first().commanders.single().damage[second.id])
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
        assertEquals(original.addPlayer(), restored.addPlayer())
        assertThrows(IllegalArgumentException::class.java) {
            Game.decode(original.copy(angles = listOf(1f)).encode())
        }
    }
}
