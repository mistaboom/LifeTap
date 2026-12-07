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
            checkTargets(TableLayout(game, 448f, 997f))
            checkTargets(TableLayout(game.start(), 448f, 997f))
            checkExpanded(game, 448f, 997f)
        }
    }

    @Test
    fun pixelTotalsStayCenteredWithInlineControlsAndThroughRotation() {
        val game = pixelTable()
        val idle = TableLayout(game, 448f, 997f)
        val turned =
            game.update(1) { it.withRotation(315) }.addCommander(1).setCounter(1, "Poison", 2)
        val selected = TableLayout(turned, 448f, 997f, idle)
        val play = TableLayout(turned.start(), 448f, 997f, selected)
        val expected = listOf(Pt(336f, 249.25f), Pt(336f, 747.75f), Pt(112f, 498.5f))
        val presets = setOf(Action.PRESET_UP, Action.PRESET_DOWN)
        for (table in listOf(idle, selected, play)) {
            checkTargets(table)
            table.seats.forEachIndexed { i, seat ->
                assertEquals(expected[i].x, seat.number.x, .01f)
                assertEquals(expected[i].y, seat.number.y, .01f)
                assertEquals(table.game.players[i].rotation.toFloat(), seat.rotation, .01f)
            }
            val visible = table.targets.filter { it.action in presets }
            if (table.game.playing) assertTrue(visible.isEmpty())
            else
                table.game.players.forEach { p ->
                    assertEquals(
                        presets,
                        visible.filter { it.id == p.id }.map { it.action }.toSet(),
                    )
                }
        }
        val resized = TableLayout(turned.copy(angles = listOf(270f, 15f, 90f)), 448f, 997f, play)
        assertNotEquals(idle.seats.first().number, resized.seats.first().number)
        resized.seats.forEachIndexed { i, seat ->
            assertTrue((seat.number - resized.board.sectors[i].center).length() < .01f)
        }
        checkTargets(resized)
    }

    @Test
    fun menuOnlyOpensDuringPlayAndOwnsItsWholeDisk() {
        val game = pixelTable()
        val setup = TableLayout(game, 448f, 997f, menuProgress = 1f)
        assertTrue(setup.menuButtons.isEmpty())
        assertEquals(0f, setup.menuProgress)
        val table = TableLayout(game.start(), 448f, 997f, menuProgress = 1f)
        val center = table.board.center
        assertEquals(
            listOf(Action.DICE, Action.RESTART, Action.MENU),
            table.menuButtons.map { it.action },
        )
        assertEquals(table.menuButtons + table.hub, table.targets)
        checkTargets(table)
        val (dice, restart, menu) = table.menuButtons.map { it.at }
        assertTrue(dice.y < center.y && restart.x > center.x && menu.x < center.x)
        assertEquals((dice - restart).length(), (restart - menu).length(), .01f)
        assertEquals((menu - dice).length(), (restart - menu).length(), .01f)
        val rim = center + Pt(99f, 0f)
        assertEquals(Action.RESTART, table.hit(rim).action)
        assertEquals(Action.MENU, table.hit(center - Pt(99f, 0f)).action)
        assertEquals(Action.DICE, table.hit(center - Pt(0f, 99f)).action)
        assertNull(table.dropRecipient(rim))
        val outside = center + Pt(150f, 0f)
        assertNotNull(table.dropRecipient(outside))
        assertNotEquals(Action.BACKGROUND, table.hit(outside).action)
    }

    @Test
    fun expandedSeatsClearTheDiskIncludingTheLongSideOfATable() {
        for (game in
            (2..6).map { Game.create(it) } +
                pixelTable() +
                Game.create(2, angles = listOf(270f, 90f))) {
            checkExpanded(game, 448f, 997f)
            checkExpanded(game, 360f, 800f)
        }
        val open = TableLayout(pixelTable().start(), 448f, 997f, menuProgress = 1f)
        val half = open.seats.last().number
        assertEquals((224f - open.menuRadius) / 2f, half.x, .01f)
        assertEquals(498.5f, half.y, .01f)
    }

    @Test
    fun animationReusesFittedEndpointsAndMovesEveryTargetContinuously() {
        val game = pixelTable().start()
        val closed = TableLayout(game, 448f, 997f)
        val open = TableLayout(game, 448f, 997f, closed, 1f)
        val halfway = TableLayout(game, 448f, 997f, open, .5f)
        val back = TableLayout(game, 448f, 997f, halfway, 0f)
        for (i in closed.seats.indices) {
            val a = closed.seats[i]
            val b = open.seats[i]
            val mid = halfway.seats[i]
            assertSame(a, back.seats[i])
            assertTrue((mid.number - (a.number + b.number) * .5f).length() < .01f)
            assertEquals((a.size + b.size) / 2, mid.size, .01f)
            for (j in a.controls.indices) {
                assertEquals(a.controls[j].action, b.controls[j].action)
                assertTrue(
                    (mid.controls[j].at - (a.controls[j].at + b.controls[j].at) * .5f).length() <
                        .01f
                )
            }
        }
    }

    @Test
    fun toolsAvoidTheGrowingMenuAndMovingSignsOnDiagonalBoards() {
        for ((angles, rotation) in
            listOf(
                listOf(270f, 294.19666f, 90f) to 45,
                listOf(270f, 294.19666f, 90f) to 60,
                listOf(30f, 210f) to 255,
            )) {
            val game =
                Game.create(angles.size, angles = angles)
                    .update(1) { it.withRotation(rotation) }
                    .start()
            var table = TableLayout(game, 448f, 997f)
            for (step in 0..20) {
                table = TableLayout(game, 448f, 997f, table, step / 20f)
                for (seat in table.seats) for (target in seat.controls) {
                    assertEquals("Frame $step, $angles", target, table.hit(target.at))
                    val gap = (target.at - table.board.center).length() - table.menuRadius
                    assertTrue("Frame $step, $angles, $target", gap >= target.radius - .1f)
                }
            }
        }
    }

    private fun checkExpanded(game: Game, width: Float, height: Float) {
        val table = TableLayout(game.start(), width, height, menuProgress = 1f)
        checkTargets(table)
        table.seats.forEachIndexed { index, seat ->
            val context = "$width x $height, ${game.angles}, seat $index, angle ${seat.rotation}"
            assertEquals(context, index, table.board.hit(seat.number))
            assertTrue(context, seat.size > 24f)
            seat.controls.forEach { target ->
                val gap = (target.at - table.board.center).length() - table.menuRadius
                assertTrue("$context $target has only $gap clearance", gap >= target.radius - .1f)
                assertEquals(context, target.action, table.hit(target.at).action)
                assertEquals(context, index, table.board.hit(target.at))
            }
        }
    }
}
