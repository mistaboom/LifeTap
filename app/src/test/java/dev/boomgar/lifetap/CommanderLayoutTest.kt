package dev.boomgar.lifetap

import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.model.Game
import org.junit.Assert.*
import org.junit.Test

class CommanderLayoutTest {
    @Test
    fun rotationOffPreservesManualFacingForTotalsFlagsAndWholeSliceTaps() {
        val game =
            Game.create(3).update(2) { it.withRotation(45) }.addCommander(1).start().dismissOpeningRoll()
        val sourceId = game.players.first().commanders.last().id
        for (progress in listOf(0f, .5f, 1f)) {
            val linked = TableLayout(
                game,
                448f,
                997f,
                damageCommander = sourceId,
                damageProgress = progress,
                preferences = TablePreferences(rotateCommanderTotals = false),
            )
            assertWholeSliceTaps(linked, requireNotNull(linked.damageSource))
            for (p in game.players.drop(1)) {
                val seat = linked.seat(p.id)
                assertEquals(p.rotation.toFloat(), seat.rotation)
                assertTrue(seat.controls.all { it.angle == seat.rotation })
                assertTrue(seat.controls.all { it.commander == sourceId })
                assertEquals(1, seat.controls.count { it.action == Action.DAMAGE_TOTAL })
            }
        }
    }

    @Test
    fun linkedPillsAndTapDirectionsFollowEveryAttackerWithoutChangingTheLayout() {
        for (n in 2..6) {
            val game = (if (n == 3) pixelTable() else Game.create(n)).start().dismissOpeningRoll()
            val original = TableLayout(game, 448f, 997f)
            for (owner in game.players) {
                val id = owner.commanders.single().id
                val linked =
                    TableLayout(
                        game,
                        448f,
                        997f,
                        original,
                        damageCommander = id,
                        damageProgress = 1f,
                    )
                assertEquals(original.seats.map { it.number }, linked.normalSeats.map { it.number })
                assertEquals(n - 1, linked.scorePills.count { it != null })
                val source = requireNotNull(linked.damageSource)
                assertEquals(listOf(source), linked.targets.filter { it.action == Action.CROWN })
                assertWholeSliceTaps(linked, source)
                for ((index, seat) in linked.seats.withIndex()) {
                    assertEquals(owner.rotation.toFloat(), seat.rotation)
                    if (owner.id == game.players[index].id) {
                        assertNull(linked.scorePills[index])
                        assertEquals(linked.damageSource, linked.hit(seat.number))
                        continue
                    }
                    val pill = requireNotNull(linked.scorePills[index])
                    val edge = pill.edgeToward(source.at)
                    val ray = source.at - pill.center
                    val step = ray * (.1f / ray.length())
                    assertTrue(pill.contains(edge - step))
                    assertFalse(pill.contains(edge + step))
                    assertEquals(0f, (edge - pill.center).rotate(-ray.angle()).y, .01f)
                    val tally =
                        seat.controls.single {
                            it.action == Action.DAMAGE_TOTAL
                        }
                    assertEquals(id, tally.commander)
                    assertEquals(seat.rotation, tally.angle)
                    assertTrue(linked.hit(tally.at) in seat.controls)
                    assertTrue(linked.readOnly(tally))
                    assertFalse(pill.contains(tally.at))
                    for (sign in
                        seat.controls.filter {
                            it.action == Action.UP || it.action == Action.DOWN
                        }) {
                        assertTrue(pill.contains(sign.at))
                        assertEquals(sign, linked.hit(sign.at))
                        val side = if (sign.action == Action.UP) -1f else 1f
                        assertEquals(
                            sign,
                            linked.hit(seat.number + Pt(0f, side * 10f).rotate(seat.rotation)),
                        )
                        assertEquals(id, sign.commander)
                    }
                }
            }
        }
    }

    private fun assertWholeSliceTaps(layout: TableLayout, source: Target) {
        // Include the counter row, former hub and hidden crowns.
        for (x in 14..434 step 30) for (y in 18..978 step 30) {
            val point = Pt(x.toFloat(), y.toFloat())
            val index = layout.board.hit(point)
            val id = layout.game.players[index].id
            val hit = layout.hit(point)
            if (id == source.id) {
                assertEquals(source, hit)
                continue
            }
            val signs =
                layout.seats[index].controls.filter {
                    it.action == Action.UP || it.action == Action.DOWN
                }
            assertTrue(hit in signs)
            // Either sign is equally close for taps exactly on the split.
            val nearest = signs.minOf { (point - it.at).length() }
            assertEquals(nearest, (point - hit.at).length(), .001f)
        }
    }

    @Test
    fun partnersHaveOneConnectionPerOpponentAndIndependentPersistentTotals() {
        val setup = Game.create(3).addCommander(1).addCommander(2)
        val first = setup.players.first().commanders[0].id
        val second = setup.players.first().commanders[1].id
        val game =
            setup
                .start()
                .dismissOpeningRoll()
                .adjustCommanderLife(first, 2, -4)
                .adjustCommanderLife(second, 2, -6)
        val linked = TableLayout(game, 448f, 997f, damageCommander = second, damageProgress = 1f)
        assertEquals(second, linked.damageSource?.commander)
        assertEquals(2, linked.scorePills.count { it != null })
        assertEquals(1, linked.targets.count { it.action == Action.CROWN })
        fun ids(layout: TableLayout, id: Int) =
            layout.targets
                .filter { it.action == Action.DAMAGE_TOTAL && it.id == id }
                .map { it.commander }
        assertEquals(listOf(first, second), ids(linked, 2))
        assertEquals(listOf(second), ids(linked, 3))
        val normal = TableLayout(Game.decode(game.encode()), 448f, 997f, linked)
        assertEquals(listOf(first, second), ids(normal, 2))
        assertTrue(ids(normal, 3).isEmpty())
        val corrected = TableLayout(game.adjustCommanderLife(first, 2, 4), 448f, 997f, normal)
        assertEquals(listOf(second), ids(corrected, 2))
    }

    @Test
    fun twoTeamsCanSelectAndRestoreAllEightCommandersIndependently() {
        var game = Game.create(2)
        for (team in game.players) repeat(3) { game = game.addCommander(team.id) }
        game = game.start(rollForFirst = false)
        for ((index, team) in game.players.withIndex()) {
            val opponent = game.players[1 - index].id
            for ((i, commander) in team.commanders.withIndex()) {
                game = game.setCasts(commander.id, i).adjustCommanderLife(commander.id, opponent, -i - 1)
            }
        }
        val restored = Game.decode(game.encode())
        assertEquals(game, restored)
        val table = TableLayout(restored, 412f, 916f)
        for ((index, team) in restored.players.withIndex()) {
            assertEquals(30, team.life)
            val opponent = restored.players[1 - index].id
            val crowns = table.seat(team.id).controls.filter { it.action == Action.CROWN }
            assertEquals(listOf("1", "2", "3", "4"), crowns.map { it.caption })
            for ((i, crown) in crowns.withIndex()) {
                assertEquals(crown, table.hit(crown.at))
                val commander = team.commanders[i]
                assertEquals(commander.id, crown.commander)
                assertEquals(i * 2, commander.tax)
                assertEquals(mapOf(opponent to i + 1), commander.damage)
                val flag = table.seat(opponent).controls.single {
                    it.action == Action.DAMAGE_TOTAL && it.commander == commander.id
                }
                assertEquals(flag, table.hit(flag.at))
            }
        }
    }

    @Test
    fun crowdedRowsMoveContinuouslyAsBothMenuRingsExpand() {
        var game = Game.create(6)
        for (p in game.players) game = game.addCommander(p.id)
        for (owner in game.players) for (c in owner.commanders) for (other in game.players) {
            if (other.id != owner.id) game = game.setDamage(c.id, other.id, 3)
        }
        game = game.start().dismissOpeningRoll()
        var previous = TableLayout(game, 448f, 997f)
        for (step in 1..40) {
            val frame =
                TableLayout(
                    game,
                    448f,
                    997f,
                    previous,
                    (step / 20f).coerceAtMost(1f),
                    Action.DICE,
                    (step / 20f - 1f).coerceAtLeast(0f),
                )
            for ((i, seat) in frame.normalSeats.withIndex()) {
                val totals = seat.controls.filter { it.action == Action.DAMAGE_TOTAL }
                assertEquals(10, totals.size)
                for (t in totals) {
                    val from =
                        previous.normalSeats[i].controls.single {
                            it.action == Action.DAMAGE_TOTAL && it.commander == t.commander
                        }
                    assertTrue("Jump at frame $step for $t", (from.at - t.at).length() < 12f)
                    assertTrue((t.at - frame.board.center).length() >= frame.outerRadius + t.radius)
                    assertTrue(t.radius > 0f)
                }
            }
            previous = frame
        }
    }
}
