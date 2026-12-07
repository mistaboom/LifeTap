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
                assertEquals(TableMetrics.flagRadius, t.radius)
                assertEquals(0f, (t.at - button.at).rotate(-seat.rotation).y, .01f)
            }
        }
    }

    @Test
    fun stackAndMultipleFlagsStayIndividuallyReachableInSetupAndPlay() {
        val keys = listOf("Poison", "Energy", "Experience")
        for (n in 2..6) {
            val setup = keys.fold(Game.create(n)) { game, key -> game.setCounter(1, key, 1) }
            for (game in listOf(setup, setup.start().dismissOpeningRoll())) {
                val table = TableLayout(game, 448f, 997f)
                val plain =
                    TableLayout(game.update(1) { it.copy(counters = emptyMap()) }, 448f, 997f)
                val seat = table.seats.first()
                val row = seat.controls
                assertEquals(
                    plain.seats.first(),
                    seat.copy(controls = row.filterNot { it.action == Action.COUNTER_VALUE }),
                )
                val stack = row.single { it.action == Action.COUNTERS }
                assertEquals(stack, table.hit(stack.at))
                val flags = row.filter { it.action == Action.COUNTER_VALUE }
                assertEquals(keys.toSet(), flags.map { it.key }.toSet())
                for (flag in flags) {
                    assertTrue(flag.radius > 0f)
                    for (side in listOf(-1f, 0f, 1f)) {
                        val point = flag.at + direction(flag.angle) * (side * flag.extension)
                        assertEquals(flag, table.hit(point))
                    }
                }
            }
        }
    }

    @Test
    fun fullPartnerTablesKeepEveryFlagInsideTheSeatAndClearOfCountersAndMenus() {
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
                    val row =
                        seat.withDamageRow(
                            table.board,
                            i,
                            table.outerRadius,
                            ids,
                            counterKeys = listOf("Poison", "Energy"),
                        )
                    val totals = row.controls.filter { it.action == Action.DAMAGE_TOTAL }
                    assertEquals(ids, totals.map { it.commander })
                    val counters = row.controls.filter { it.action == Action.COUNTER_VALUE }
                    assertEquals(listOf("Poison", "Energy"), counters.map { it.key })
                    for (t in totals + counters) {
                        assertTrue(t.radius > 0f)
                        assertEquals(i, table.board.hit(t.at))
                        fun distance(point: Pt, extra: Float = 0f): Float {
                            val local = (point - t.at).rotate(-t.angle)
                            return hypot(max(0f, abs(local.x) - t.extension - extra), local.y)
                        }
                        assertTrue(
                            distance(table.board.center) >= table.outerRadius + t.radius - .01f
                        )
                        assertTrue(
                            distance(Pt(table.board.center.x, TableMetrics.cameraY)) >=
                                TableMetrics.cameraClearance + t.radius - .01f
                        )
                        for (side in listOf(-1f, 1f)) {
                            val cap = t.at + direction(t.angle) * (side * t.extension)
                            for (angle in 0 until 360 step 15) {
                                val point = cap + direction(angle.toFloat()) * t.radius
                                assertTrue(
                                    point.x in 0f..table.board.width &&
                                        point.y in 0f..table.board.height
                                )
                                assertEquals(i, table.board.hit(point))
                            }
                        }
                        for (other in row.controls) {
                            if (other == t) continue
                            assertTrue(
                                "$t overlaps $other",
                                distance(other.at, other.extension) >=
                                    t.radius +
                                        other.radius +
                                        TableMetrics.flagSpacing * t.radius /
                                            TableMetrics.flagRadius - .01f,
                            )
                        }
                    }
                }
            }
        }
    }
}
