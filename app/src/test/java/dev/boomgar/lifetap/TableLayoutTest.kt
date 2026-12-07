package dev.boomgar.lifetap

import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.model.Game
import org.junit.Assert.*
import org.junit.Test

/** Two seats on the right and a single long seat on the left. */
internal fun pixelTable(): Game =
    Game.create(3, angles = listOf(270f, 0f, 90f))
        .update(1) { it.withRotation(270) }
        .update(2) { it.withRotation(270) }
        .update(3) { it.withRotation(90) }

class TableLayoutTest {
    private fun checkTargets(table: TableLayout) {
        for (target in table.targets) {
            val hit = table.hit(target.at)
            val context = "${table.seats.size} seats, playing ${table.game.playing}, $target"
            assertEquals(context, target.action, hit.action)
            assertEquals(context, target.id, hit.id)
            assertEquals(context, target.ray, hit.ray)
            assertEquals(context, target.commander, hit.commander)
            val sign =
                when (target.action) {
                    Action.UP,
                    Action.PRESET_UP -> -1
                    Action.DOWN,
                    Action.PRESET_DOWN -> 1
                    else -> continue
                }
            val seat = table.seat(target.id)
            val local = (target.at - seat.number).rotate(-seat.rotation)
            assertEquals(context, 0f, local.x, .01f)
            assertTrue(context, sign * local.y > 0f)
        }
    }

    @Test
    fun defaultControlsAreReachableIncludingEachSeatsInlinePresets() {
        for (n in 2..6) {
            val game = Game.create(n)
            checkTargets(TableLayout(game, 412f, 916f))
            checkTargets(TableLayout(game.start(), 412f, 916f))
            for (p in game.players) checkTargets(TableLayout(game, 412f, 916f, editingSeat = p.id))
        }
    }

    @Test
    fun toolsStayNearTheHubOnTheTAndDefaultBoards() {
        for (game in (2..6).map { Game.create(it) } + pixelTable()) {
            for (phase in listOf(game, game.start())) {
                val table = TableLayout(phase, 448f, 997f)
                val hub = table.board.center
                for (seat in table.seats) {
                    val tools =
                        seat.controls.filter {
                            it.action in setOf(Action.COMMANDERS, Action.CROWN, Action.COUNTERS)
                        }
                    val middle = tools.map { it.at }.reduce(Pt::plus) * (1f / tools.size)
                    // The long side of a T has its number directly beside the hub.
                    // Allow the tools one extra button width to flank it.
                    assertTrue(
                        "Tools at $middle, number at ${seat.number}, rays ${table.board.angles}",
                        (middle - hub).length() <
                            (seat.number - hub).length() + TableMetrics.controlStep,
                    )
                }
            }
        }
    }

    @Test
    fun narrowDiagonalSeatsKeepTheirControlsThroughEveryRotation() {
        val sample =
            Game.create(3, angles = listOf(270f, 294.19666f, 90f))
                .addCommander(1)
                .setCounter(1, "Poison", 3)
        for (angle in 0 until 360 step 15) {
            val game = sample.update(1) { it.withRotation(angle) }
            checkTargets(TableLayout(game, 448f, 997f, editingSeat = 1))
            checkTargets(TableLayout(game.start(), 448f, 997f))
        }
    }

    @Test
    fun pixelTotalsStayCenteredWhenControlsAppearAndTheSeatTurns() {
        val game = pixelTable()
        val idle = TableLayout(game, 448f, 997f)
        val edit = TableLayout(game, 448f, 997f, idle, editingSeat = 1)
        val turned =
            game.update(1) { it.withRotation(315) }.addCommander(1).setCounter(1, "Poison", 2)
        val selected = TableLayout(turned, 448f, 997f, edit, editingSeat = 2)
        val play = TableLayout(turned.start(), 448f, 997f, selected)
        val expected = listOf(Pt(336f, 249.25f), Pt(336f, 747.75f), Pt(112f, 498.5f))
        val presets = setOf(Action.PRESET_UP, Action.PRESET_DOWN)
        assertEquals(idle.targets, edit.targets.filterNot { it.action in presets })
        assertEquals(idle.seat(1).size, edit.seat(1).size, .01f)
        for ((table, chosen) in listOf(idle to null, edit to 1, selected to 2, play to null)) {
            checkTargets(table)
            table.seats.forEachIndexed { i, seat ->
                assertEquals(expected[i].x, seat.number.x, .01f)
                assertEquals(expected[i].y, seat.number.y, .01f)
                assertEquals(table.game.players[i].rotation.toFloat(), seat.rotation, .01f)
            }
            val visible = table.targets.filter { it.action in presets }
            if (chosen == null) assertTrue(visible.isEmpty())
            else {
                assertEquals(presets, visible.map { it.action }.toSet())
                assertTrue(visible.all { it.id == chosen })
            }
        }
        val resized = TableLayout(turned.copy(angles = listOf(270f, 15f, 90f)), 448f, 997f, play)
        assertNotEquals(edit.seats.first().number, resized.seats.first().number)
        resized.seats.forEachIndexed { i, seat ->
            assertTrue((seat.number - resized.board.sectors[i].center).length() < .01f)
        }
        checkTargets(resized)
    }
}
