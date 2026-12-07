package dev.boomgar.lifetap

import dev.boomgar.lifetap.geometry.*
import dev.boomgar.lifetap.model.Game
import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

class DamageRowTest {
    @Test
    fun twoPartnersFitBesideTheCounterWithoutMovingTheScore() {
        val layout = TableLayout(Game.create(2).start(), 448f, 997f)
        layout.seats.forEachIndexed { i, seat ->
            assertSame(seat, seat.withDamageRow(layout.board, i, layout.outerRadius, emptyList()))
            val ids = listOf(21, 22)
            val row = seat.withDamageRow(layout.board, i, layout.outerRadius, ids)
            val button = row.controls.single { it.action == Action.COUNTERS }
            val totals = row.controls.filter { it.action == Action.DAMAGE_TOTAL }
            assertEquals(seat.number, row.number)
            assertEquals(seat.size, row.size)
            assertEquals(ids, totals.map { it.commander })
            for (t in totals) {
                assertEquals(button.id, t.id)
                assertEquals(seat.rotation, t.angle)
                assertEquals(TableMetrics.damageRadius, t.radius)
                assertEquals(0f, (t.at - button.at).rotate(-seat.rotation).y, .01f)
            }
        }
    }

    @Test
    fun fullPartnerTablesKeepEveryTotalInsideTheSeatAndClearOfPinnedCountersAndMenus() {
        val ids = (1..10).toList()
        for (rays in listOf(emptyList(), listOf(270f, 294.19666f, 90f))) {
            var game = Game.create(if (rays.isEmpty()) 6 else 3, angles = rays)
            for (player in game.players) game =
                game.setCounter(player.id, "Poison", 3).addCommander(player.id)
            for (step in 0..2) {
                val table =
                    TableLayout(
                        game.start(),
                        448f,
                        997f,
                        menuProgress = min(1, step).toFloat(),
                        outer = Action.DICE,
                        outerProgress = max(0, step - 1).toFloat(),
                    )
                table.seats.forEachIndexed { i, seat ->
                    val row = seat.withDamageRow(table.board, i, table.outerRadius, ids)
                    val totals = row.controls.filter { it.action == Action.DAMAGE_TOTAL }
                    assertEquals(ids, totals.map { it.commander })
                    for (t in totals) {
                        assertEquals(i, table.board.hit(t.at))
                        assertTrue(
                            (t.at - table.board.center).length() >= table.outerRadius + t.radius
                        )
                        assertTrue(
                            (t.at - Pt(table.board.center.x, TableMetrics.cameraY)).length() >=
                                TableMetrics.cameraClearance + t.radius
                        )
                        for (other in row.controls) {
                            if (other == t) continue
                            val local = (t.at - other.at).rotate(-other.angle)
                            val extra =
                                if (other.action == Action.COUNTERS) other.radius * .7f else 0f
                            val distance = hypot(max(0f, abs(local.x) - extra), local.y)
                            assertTrue("$t overlaps $other", distance >= t.radius + other.radius)
                        }
                    }
                }
            }
        }
    }
}
