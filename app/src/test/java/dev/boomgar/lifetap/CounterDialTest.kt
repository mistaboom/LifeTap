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
            // The picker keeps the common symbols on the same ring used for adjustments.
            fun side(table: TableLayout, sign: Float) =
                table.hit(table.board.center + above * (edit.outerRadius * .85f * sign))
            assertEquals(symbols.first(), side(picker, 1f))
            assertEquals(Action.COUNTER_UP, side(edit, 1f).action)
            assertEquals(Action.COUNTER_DOWN, side(edit, -1f).action)
        }
    }

    @Test
    fun menusKeepOneCenterAndEqualBandsOnFullAndNarrowScreens() {
        val setup = Game.create(2).adjustCounter(2, "Poison", 6)
        val commander = setup.players.first().commanders.single().id
        val playing = setup.start().dismissOpeningRoll().setDamage(commander, 2, 3)
        for (width in listOf(448f, 360f, 320f)) {
            val height = width * 2.2f
            val scale = minOf(1f, width / 400f)
            val centerRadius = 40f * scale
            val band = 60f * scale
            val first = centerRadius + band
            val second = first + band
            fun verify(table: TableLayout, inner: List<Target>, outer: List<Target> = emptyList()) {
                assertEquals(centerRadius, table.hub.radius, .01f)
                assertEquals(if (outer.isEmpty()) first else second, table.outerRadius, .01f)
                val center = table.board.center
                fun checkBand(buttons: List<Target>, start: Float) {
                    for (button in buttons) {
                        val offset = button.at - center
                        assertEquals(button.toString(), start + band / 2f, offset.length(), .01f)
                        assertEquals(button.toString(), band / 2f, button.radius, .01f)
                        // Test just inside both edges, including the shared boundary between rings.
                        val ray = offset * (1f / offset.length())
                        for (r in listOf(start + 1f, start + band - 1f)) {
                            assertEquals(button, table.hit(center + ray * r))
                        }
                    }
                }
                assertTrue(inner.isNotEmpty())
                checkBand(inner, centerRadius)
                checkBand(outer, first)
            }
            for (phase in listOf(setup, playing)) {
                val idle = TableLayout(phase, width, height)
                assertEquals(centerRadius, idle.hub.radius, .01f)
            }
            val remove =
                TableLayout(setup, width, height, outer = Action.DISABLE, outerProgress = 1f)
            verify(remove, remove.outerButtons)
            val main = TableLayout(playing, width, height, menuProgress = 1f)
            verify(main, main.menuButtons)
            for (branch in listOf(Action.DICE, Action.PENCIL, Action.RESTART)) {
                val expanded = TableLayout(playing, width, height, main, 1f, branch, 1f)
                verify(expanded, expanded.menuButtons, expanded.outerButtons)
            }
            fun counters(menu: CounterMenu) =
                TableLayout(
                    playing,
                    width,
                    height,
                    outer = Action.COUNTERS,
                    outerProgress = 1f,
                    counterMenu = menu,
                )
            for (menu in listOf(CounterMenu(2, "Poison"), CounterMenu(2, commander = commander))) {
                val edit = counters(menu)
                verify(
                    edit,
                    edit.targets.filter {
                        it.action == Action.COUNTER_UP || it.action == Action.COUNTER_DOWN
                    },
                )
                assertEquals(
                    Action.HUB,
                    edit.hit(edit.board.center + Pt(0f, centerRadius - 1f)).action,
                )
            }
            val picker = counters(CounterMenu(2))
            val common = CounterCatalog.builtIns.take(5).map { it.key }
            val symbols =
                picker.targets.filter {
                    it.action == Action.COUNTER_PICK || it.action == Action.COUNTER_CUSTOM
                }
            verify(
                picker,
                symbols.filter { it.key in common },
                symbols.filter { it.key !in common },
            )
            val name = counters(CounterMenu(2, name = CounterName("A")))
            verify(
                name,
                name.targets.filter {
                    it.action == Action.COUNTER_SAVE || it.action == Action.COUNTER_CANCEL
                },
                name.targets.filter { it.action == Action.COUNTER_CHAR },
            )
        }
    }

    @Test
    fun fullSizeFlagsMatchThePaintedStackAndCrownDisks() {
        val start = Game.create(2).adjustCounter(2, "Poison", 6).start().dismissOpeningRoll()
        val commander = start.players.first().commanders.single().id
        val table = TableLayout(start.setDamage(commander, 2, 3), 448f, 997f)
        val controls = table.seat(2).controls
        for (action in
            listOf(Action.COUNTERS, Action.CROWN, Action.COUNTER_VALUE, Action.DAMAGE_TOTAL)) {
            val button = controls.single { it.action == action }
            val painted =
                when (action) {
                    Action.COUNTERS,
                    Action.CROWN ->
                        button.radius * (1f - TableMetrics.pillInset / TableMetrics.controlRadius)
                    else -> button.radius
                }
            assertEquals(action.name, 20f, painted, .01f)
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
                    assertEquals(closed.hub.radius, frame.hub.radius, .01f)
                    assertEquals(if (menu.editing) 1 else 2, frame.rings.size)
                    for (band in frame.rings) {
                        assertEquals(
                            TableMetrics.ringWidth * i / 10f,
                            band.outer - band.inner,
                            .01f,
                        )
                    }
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
