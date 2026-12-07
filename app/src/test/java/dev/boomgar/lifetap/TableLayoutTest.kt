package dev.boomgar.lifetap

import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.geometry.direction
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
    fun crownsSitInsideTheTotalsAndCountersSitOutsideOnDefaultAndTBoards() {
        for (game in (2..6).map { Game.create(it) } + pixelTable()) {
            for (phase in listOf(game, game.start())) {
                val table = TableLayout(phase, 448f, 997f)
                val hub = table.board.center
                for (seat in table.seats) {
                    val crown =
                        seat.controls.single {
                            it.action == Action.COMMANDERS || it.action == Action.CROWN
                        }
                    val counter = seat.controls.single { it.action == Action.COUNTERS }
                    val distance = (seat.number - hub).length()
                    assertTrue(
                        "$crown on ${table.board.angles}",
                        (crown.at - hub).length() < distance,
                    )
                    assertTrue(
                        "$counter on ${table.board.angles}",
                        (counter.at - hub).length() > distance,
                    )
                    assertTrue(
                        (counter.at - Pt(hub.x, TableMetrics.cameraY)).length() >=
                            TableMetrics.cameraClearance + counter.radius
                    )
                }
            }
        }
    }

    @Test
    fun partnersAndCountersStayOnTheCenterlineWhenItIsClear() {
        for (n in listOf(2, 4)) {
            val game = Game.create(n).addCommander(1)
            for (phase in listOf(game, game.start())) {
                val table = TableLayout(phase, 448f, 997f)
                val hub = table.board.center
                for (seat in table.seats) {
                    val crowns =
                        seat.controls.filter {
                            it.action == Action.CROWN || it.action == Action.COMMANDERS
                        }
                    val middle = crowns.map { it.at }.reduce(Pt::plus) * (1f / crowns.size)
                    val counter = seat.controls.single { it.action == Action.COUNTERS }
                    val direction = (seat.number - hub).angle()
                    assertEquals(0f, (middle - hub).rotate(-direction).y, .01f)
                    assertEquals(0f, (counter.at - hub).rotate(-direction).y, .01f)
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
            listOf(Action.DICE, Action.RESTART, Action.THEMES, Action.PENCIL),
            table.menuButtons.map { it.action },
        )
        assertEquals(table.menuButtons + table.hub, table.targets)
        checkTargets(table)
        val (dice, restart, menu, pencil) = table.menuButtons.map { it.at }
        assertTrue(
            dice.y < center.y && restart.x > center.x && menu.y > center.y && pencil.x < center.x
        )
        assertEquals((dice - restart).length(), (restart - menu).length(), .01f)
        assertEquals((menu - pencil).length(), (restart - menu).length(), .01f)
        val rim = table.menuRadius - 1f
        assertEquals(Action.RESTART, table.hit(center + Pt(rim, 0f)).action)
        assertEquals(Action.PENCIL, table.hit(center - Pt(rim, 0f)).action)
        assertEquals(Action.THEMES, table.hit(center + Pt(0f, rim)).action)
        assertEquals(Action.DICE, table.hit(center - Pt(0f, rim)).action)
        val outside = center + Pt(150f, 0f)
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
    fun longSeatStackCanSlideBesideTheSignWhileTheTotalStaysCentered() {
        val game = pixelTable().start()
        var table = TableLayout(game, 448f, 997f)
        for (step in 0..20) {
            val progress = step / 20f
            table = TableLayout(game, 448f, 997f, table, menuProgress = progress)
            val seat = table.seats.last()
            assertEquals(
                (table.board.center.x - TableMetrics.menuRadius * progress) / 2f,
                seat.number.x,
                .01f,
            )
            assertEquals(table.board.center.y, seat.number.y, .01f)
            val stack = seat.controls.single { it.action == Action.COUNTERS }
            for (sign in
                seat.controls.filter { it.action == Action.UP || it.action == Action.DOWN }) {
                assertTrue(
                    "Stack crosses a sign at frame $step",
                    (stack.at - sign.at).length() >= stack.radius + sign.radius,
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

    @Test
    fun outerConfirmationOwnsLeftAndRightHalvesWithoutReplacingInnerActions() {
        val game = pixelTable().start()
        for ((outer, yes) in
            listOf(Action.RESTART to Action.CONFIRM, Action.PENCIL to Action.EDIT_LAYOUT)) {
            val table =
                TableLayout(game, 448f, 997f, menuProgress = 1f, outer = outer, outerProgress = 1f)
            val center = table.board.center
            assertEquals(listOf(yes, Action.CANCEL), table.outerButtons.map { it.action })
            assertEquals(table.menuButtons + table.outerButtons + table.hub, table.targets)
            checkTargets(table)
            for (degrees in listOf(-89f, 0f, 89f)) {
                val rim = direction(degrees) * (table.outerRadius - 1f)
                assertEquals(yes, table.hit(center + rim).action)
                assertEquals(Action.CANCEL, table.hit(center - rim).action)
            }
        }
        val inactive =
            TableLayout(
                game,
                448f,
                997f,
                menuProgress = 1f,
                outer = null,
                outerProgress = 1f,
            )
        assertEquals(inactive.menuRadius, inactive.outerRadius)
        assertTrue(inactive.outerButtons.isEmpty())
    }

    @Test
    fun themeSamplesFaceOutwardAndClearSeatControlsInBothModes() {
        for (setup in (2..6).map { Game.create(it) } + pixelTable()) {
            for (game in listOf(setup, setup.start().dismissOpeningRoll())) {
                val picker =
                    TableLayout(
                        game,
                        448f,
                        997f,
                        menuProgress = if (game.playing) 1f else 0f,
                        outer = Action.THEMES,
                        outerProgress = 1f,
                    )
                assertEquals(LifeTapTheme.themes.map { it.id }, picker.outerButtons.map { it.key })
                for (button in picker.outerButtons) {
                    val radial = button.at - picker.hub.at
                    val up = Pt(0f, -1f).rotate(button.angle)
                    assertEquals(-radial.length(), radial.dot(up), .01f)
                    assertEquals(button, picker.hit(button.at + up * (button.radius - 1f)))
                    assertEquals(button, picker.hit(button.at - up * (button.radius - 1f)))
                }
                for (seat in picker.seats) for (control in seat.controls) {
                    val gap = (control.at - picker.hub.at).length() - picker.outerRadius
                    assertTrue("Theme ring overlaps $control", gap >= control.radius - .1f)
                }
            }
        }
    }

    @Test
    fun diceWedgesFaceOutwardAndRollsReuseTheSameLayout() {
        val game = pixelTable().start()
        val dice =
            TableLayout(
                game,
                448f,
                997f,
                menuProgress = 1f,
                outer = Action.DICE,
                outerProgress = 1f,
            )
        val rolled = TableLayout(game, 448f, 997f, dice, 1f, Action.DICE, 1f, DieResult(20, 17))
        assertEquals(listOf(2, 4, 6, 8, 10, 12, 20, 100), dice.outerButtons.map { it.sides })
        checkTargets(dice)
        dice.seats.indices.forEach { assertSame(dice.seats[it], rolled.seats[it]) }
        dice.outerButtons.forEachIndexed { i, die ->
            assertEquals(Action.ROLL_DIE, die.action)
            assertEquals("d${die.sides}", die.caption)
            assertEquals(if (die.sides == 20) "17" else die.caption, rolled.outerButtons[i].caption)
            assertEquals((180f + i * 45f) % 360f, die.angle)
            for (edge in listOf(-22f, 22f)) {
                val rim =
                    dice.board.center + direction(-90f + i * 45f + edge) * (dice.outerRadius - 1f)
                assertEquals(die, dice.hit(rim))
            }
        }
    }

    @Test
    fun secondExpansionKeepsSeatsClearOfTheRingThroughoutMotion() {
        val diagonal =
            Game.create(3, angles = listOf(270f, 294.19666f, 90f)).update(1) { it.withRotation(45) }
        for (setup in
            (2..6).map { Game.create(it) } +
                pixelTable() +
                diagonal +
                Game.create(2, angles = listOf(270f, 90f))) {
            val game = setup.start()
            for ((width, height) in listOf(448f to 997f, 360f to 800f)) {
                var table = TableLayout(game, width, height, menuProgress = 1f)
                val inner = table.menuRadius
                for (step in 0..20) {
                    table = TableLayout(game, width, height, table, 1f, Action.DICE, step / 20f)
                    assertEquals(inner, table.menuRadius)
                    table.seats.forEachIndexed { i, seat ->
                        val context = "${table.board.angles}, $width, frame $step, seat $i"
                        assertEquals(context, i, table.board.hit(seat.number))
                        assertTrue(context, seat.size > 24f)
                        for (target in seat.controls) {
                            assertEquals(context, target, table.hit(target.at))
                            val gap = (target.at - table.board.center).length() - table.outerRadius
                            assertTrue(
                                "$context $target has only $gap clearance",
                                gap >= target.radius - .1f,
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun disablingCommandersUsesOneSetupRingAndKeepsPresetsClear() {
        val diagonal =
            Game.create(3, angles = listOf(270f, 294.19666f, 90f)).update(1) { it.withRotation(45) }
        for (game in (2..6).map { Game.create(it) } + pixelTable() + diagonal) {
            for ((width, height) in listOf(448f to 997f, 360f to 800f)) {
                val idle = TableLayout(game, width, height)
                var table = idle
                for (step in 1..20) {
                    table =
                        TableLayout(
                            game,
                            width,
                            height,
                            table,
                            outer = Action.DISABLE,
                            outerProgress = step / 20f,
                        )
                    assertEquals(0f, table.menuProgress)
                    assertTrue(table.menuButtons.isEmpty())
                    assertEquals(idle.dividers, table.dividers)
                    assertEquals(table.outerButtons + table.hub, table.targets)
                    assertEquals(
                        listOf(Action.CONFIRM_DISABLE, Action.CANCEL),
                        table.outerButtons.map { it.action },
                    )
                    checkTargets(table)
                    table.seats.forEachIndexed { index, seat ->
                        assertEquals(
                            idle.seats[index].controls.map { it.action },
                            seat.controls.map { it.action },
                        )
                        for (target in seat.controls) {
                            val gap = (target.at - table.board.center).length() - table.outerRadius
                            assertTrue(
                                "${table.board.angles}, $width, frame $step, $target, gap $gap",
                                gap >= target.radius - .1f,
                            )
                            assertEquals(Action.BACKGROUND, table.hit(target.at).action)
                        }
                    }
                }
                val center = table.board.center
                assertEquals(idle.hub.radius, table.menuRadius)
                assertEquals(
                    TableMetrics.menuRadius * TableMetrics.dialScale(width, height),
                    table.outerRadius,
                    .01f,
                )
                assertEquals(Action.HUB, table.hit(center).action)
                val rim = Pt(1f, table.outerRadius - 1f)
                assertEquals(Action.CONFIRM_DISABLE, table.hit(center + rim).action)
                assertEquals(Action.CANCEL, table.hit(center - rim).action)
                val back = TableLayout(game, width, height, table)
                assertEquals(idle.targets, back.targets)
                assertSame(idle.seats.first(), back.seats.first())
            }
        }
    }

    @Test
    fun setupRotationIconDoesNotPassThroughTheNumberDuringConfirmation() {
        val game = Game.create(2, angles = listOf(315f, 135f)).update(2) { it.withRotation(15) }
        var table = TableLayout(game, 448f, 997f)
        for (step in 0..20) {
            table =
                TableLayout(
                    game,
                    448f,
                    997f,
                    table,
                    outer = Action.DISABLE,
                    outerProgress = step / 20f,
                )
            val seat = table.seats[1]
            val rotate = seat.controls.single { it.action == Action.ROTATE }
            assertTrue(
                "Frame $step",
                (rotate.at - seat.number).length() > seat.size / 2f + rotate.radius,
            )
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
