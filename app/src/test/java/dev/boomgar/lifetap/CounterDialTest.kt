package dev.boomgar.lifetap

import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.model.CounterCatalog
import dev.boomgar.lifetap.model.Game
import org.junit.Assert.*
import org.junit.Test

class CounterDialTest {
    private fun ring(
        game: Game,
        menu: CounterMenu,
        progress: Float = 1f,
        previous: TableLayout? = null,
    ) =
        TableLayout(
            game,
            448f,
            997f,
            previous,
            outer = Action.COUNTERS,
            outerProgress = progress,
            counterMenu = menu,
        )

    @Test
    fun poisonAndPlusFaceTheSeatAndEveryWedgeHasItsOwnAccessibleTarget() {
        for (rotation in 0 until 360 step 15) {
            val game =
                Game.create(2).update(1) { it.withRotation(rotation) }.adjustCounter(1, "Poison", 6)
            val menu = CounterMenu(1)
            val picker = ring(game, menu)
            val symbols = picker.targets.filter { it.action == Action.COUNTER_PICK }
            assertEquals(CounterCatalog.builtIns.map { it.key }, symbols.map { it.key })
            assertEquals("Poison", symbols.first().key)
            val edit = ring(game, menu.copy(key = "Poison"))
            val above = Pt(0f, -1f).rotate(rotation.toFloat())
            for (table in listOf(picker, edit, ring(game, menu.copy(name = CounterName("A"))))) {
                val ids =
                    table.targets.mapIndexed { i, t ->
                        assertEquals(t, table.hit(t.at))
                        t.virtualId(i)
                    }
                assertEquals(ids.size, ids.distinct().size)
            }
            fun side(table: TableLayout, sign: Float) =
                table.hit(table.board.center + above * (table.outerRadius * .85f * sign))
            assertEquals(symbols.first(), side(picker, 1f))
            assertEquals(Action.COUNTER_UP, side(edit, 1f).action)
            assertEquals(Action.COUNTER_DOWN, side(edit, -1f).action)
        }
    }

    @Test
    fun movingSeatsLeaveSpaceForTheRingAndKeepTheOriginalNumberAnchor() {
        for (n in 2..6) for (playing in listOf(false, true)) {
            val setup =
                (if (n == 3) pixelTable() else Game.create(n))
                    .adjustCounter(1, "Poison", 6)
                    .adjustCounter(1, "Energy", 12)
            val game = if (playing) setup.start().dismissOpeningRoll() else setup
            val closed = TableLayout(game, 448f, 997f)
            val flag = closed.seat(1).controls.single { it.key == "Poison" }
            for (menu in listOf(CounterMenu(1), CounterMenu(1, "Poison"))) {
                var frame = closed
                for (i in 1..10) {
                    frame = ring(game, menu, i / 10f, frame)
                    if (menu.key != null) assertEquals(flag, frame.counterOrigin)
                    for (seat in frame.seats) {
                        val gap = (seat.number - frame.board.center).length() - frame.outerRadius
                        assertTrue(
                            "Score hidden, n=$n playing=$playing frame=$i",
                            gap >= seat.size * .48f,
                        )
                        for (t in seat.controls) {
                            assertTrue(
                                "Ring covers $t, n=$n playing=$playing frame=$i",
                                t.distanceToSpine(frame.board.center) >=
                                    frame.outerRadius + t.radius - .1f,
                            )
                        }
                    }
                }
            }
        }
    }
}
