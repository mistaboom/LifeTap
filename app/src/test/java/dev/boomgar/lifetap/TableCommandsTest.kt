package dev.boomgar.lifetap

import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.model.Game
import org.junit.Assert.*
import org.junit.Test

/** Exercise the same command paths without an Activity, Canvas, or Android test runner. */
class TableCommandsTest {
    private var game = Game.create(2)
    private var panel: Panel? = null
    private var ticks = 0
    private val changes = mutableListOf<Pair<Int, Int>>()
    private val commands =
        TableCommands(
            { game },
            { game = it },
            { panel = it },
            { ticks++ },
            { id, d -> changes.add(id to d) },
        )

    private fun layout(previous: TableLayout? = null) = TableLayout(game, 412f, 916f, previous)

    private fun activate(action: Action) = commands.activate(Target(action, Pt(0f, 0f), 24f))

    @Test
    fun onlyTheFinalCrownNeedsConfirmationAndOnlyConfirmationDisablesTheTable() {
        game = game.addCommander(1).addCommander(2)
        val less = layout().targets.first { it.action == Action.LESS && it.id == 1 }
        assertFalse(commands.needsDisableConfirmation(less))
        commands.activate(less)
        assertEquals(listOf(1, 2), game.players.map { it.commanders.size })
        assertTrue(commands.needsDisableConfirmation(less))
        assertFalse(commands.needsDisableConfirmation(less.copy(action = Action.MORE)))
        assertFalse(commands.needsDisableConfirmation(less.copy(id = -1)))
        val before = game
        commands.activate(less)
        activate(Action.DISABLE)
        activate(Action.CANCEL)
        assertEquals(before, game)
        assertNull(panel)
        activate(Action.CONFIRM_DISABLE)
        assertEquals(before.disableCommanders(), game)
        assertFalse(commands.needsDisableConfirmation(less))
        assertNull(panel)
    }

    @Test
    fun staleSetupControlsCannotRemoveCommandersDuringPlay() {
        val less = layout().targets.first { it.action == Action.LESS }
        game = game.start().dismissOpeningRoll()
        assertFalse(commands.needsDisableConfirmation(less))
        game = game.addCommander(less.id)
        val before = game
        commands.activate(less)
        activate(Action.CONFIRM_DISABLE)
        assertEquals(before, game)
        assertNull(panel)
    }

    @Test
    fun crownTapEnablesAllConfirmsTheLastAndShowsNoPickerAtTheLimit() {
        game = game.disableCommanders()
        val crown = layout().targets.first { it.action == Action.COMMANDERS }
        assertFalse(commands.needsDisableConfirmation(crown))
        commands.activate(crown)
        assertTrue(game.players.all { it.commanders.size == 1 })
        assertNull(panel)

        val enabled = game
        assertTrue(commands.needsDisableConfirmation(crown))
        commands.activate(crown)
        assertEquals(enabled, game)
        assertNull(panel)

        repeat(Game.MAX_COMMANDERS - 1) { game = game.addCommander(crown.id) }
        assertFalse(commands.needsDisableConfirmation(crown))
        commands.activate(crown)
        assertNull(panel)
        assertEquals(Game.MAX_COMMANDERS, game.players.first().commanders.size)
    }

    @Test
    fun staleSetupCrownDuringPlayNeverOpensTheDisableWheel() {
        val crown = layout().targets.first { it.action == Action.COMMANDERS }
        game = game.start().dismissOpeningRoll()
        assertFalse(commands.needsDisableConfirmation(crown))
        commands.activate(crown)
        assertNull(panel)
    }

    @Test
    fun editingResetsProgressAndStartRollsAgain() {
        game = game.start().dismissOpeningRoll().adjustLife(1, -40).setCounter(2, "Poison", 3)
        val prior = game
        activate(Action.EDIT_LAYOUT)
        assertFalse(game.playing)
        assertEquals(Game.create(2).players, game.players)
        assertTrue(game.openingRoll.isEmpty())
        activate(Action.HUB)
        assertEquals(prior.openingRollNumber + 1, game.openingRollNumber)
        assertTrue(game.showOpeningRoll)
        assertNull(panel)
    }

    @Test
    fun onlyConfirmRestartsAndRollsAgainWithoutADialog() {
        game = game.start().dismissOpeningRoll().adjustLife(1, -10).setCounter(2, "Poison", 3)
        val prior = game
        for (action in
            listOf(
                Action.HUB,
                Action.DICE,
                Action.THEMES,
                Action.PENCIL,
                Action.RESTART,
                Action.ROLL_DIE,
                Action.CANCEL,
            )) {
            activate(action)
            assertEquals(prior, game)
            assertNull(panel)
        }
        activate(Action.CONFIRM)
        assertTrue(game.playing)
        assertTrue(game.showOpeningRoll)
        assertEquals(prior.newGame().players, game.players)
        assertEquals(prior.openingRollNumber + 1, game.openingRollNumber)
        assertEquals(game.players.size, game.openingRoll.size)
        assertNull(panel)
    }

    @Test
    fun playOnlyCommandsCannotRestartASetupInProgress() {
        val setup = game
        activate(Action.CONFIRM)
        activate(Action.EDIT_LAYOUT)
        assertEquals(setup, game)
        assertNull(panel)
    }

    @Test
    fun presetStepsAreSharedWithoutOpeningADialog() {
        val number = layout().targets.first { it.action == Action.PRESET_UP }
        commands.activate(number)
        assertEquals(listOf(60, 60), game.players.map { it.life })
        game = game.adjustLife(number.id, -60)
        commands.activate(number.copy(action = Action.PRESET_UP))
        assertEquals(0, game.players.first().life)
        commands.activate(number.copy(action = Action.PRESET_DOWN))
        assertEquals(listOf(40, 40), game.players.map { it.life })
        assertEquals(2, ticks)
        assertTrue(changes.isEmpty())
        assertNull(panel)
    }

    @Test
    fun plusThenMinusAtEveryDividerRestoresTheOriginalPlayersWithoutADialog() {
        val owner = game.players.first()
        val target = game.players.last()
        game =
            game
                .addCommander(owner.id)
                .dealDamage(owner.commanders.first().id, target.id, 9)
                .setCounter(target.id, "Poison", 3)
                .update(owner.id) { it.withRotation(45) }
        val players = game.players
        for (ray in players.indices) {
            commands.activate(layout().dividers.first { it.action == Action.ADD && it.ray == ray })
            assertEquals(3, game.players.size)
            assertFalse(game.players.last().id in players.map { it.id })
            commands.activate(
                layout().dividers.first { it.action == Action.REMOVE && it.ray == ray }
            )
            assertNull(panel)
            assertEquals(players, game.players)
        }
    }

    @Test
    fun everyDividerGivesTheSameRosterAndPaletteForEachCount() {
        for (count in 2..6) {
            val initial = Game.create(count).update(1) { it.withRotation(45) }.addCommander(1)
            for (action in listOf(Action.ADD, Action.REMOVE)) {
                game = initial
                val buttons = layout().dividers.filter { it.action == action }
                val results = buttons.map { button ->
                    game = initial
                    commands.activate(button)
                    assertEquals(game.players.indices.toList(), game.players.map { it.color })
                    assertEquals(initial.players.first(), game.players.first())
                    game
                }
                if (buttons.isNotEmpty()) {
                    assertEquals(count, results.size)
                    assertEquals(1, results.distinct().size)
                }
            }
        }
    }

    @Test
    fun aRosterChangeRebuildsCachedTargetsAndPreservesChosenFacing() {
        val before = layout()
        commands.activate(before.targets.first { it.action == Action.ROTATE })
        commands.activate(before.dividers.first { it.action == Action.ADD })
        val after = layout(before)
        assertEquals(3, after.seats.size)
        assertEquals(225f, after.seat(1).rotation)
        assertEquals(3, after.board.angles.size)
        assertTrue(after.targets.all { after.hit(it.at).action == it.action })
    }

    @Test
    fun damageAdjustmentsOnlyReportTheLifeActuallyRestored() {
        game = game.start().dismissOpeningRoll()
        val commander = game.players.first().commanders.single().id
        val board = TableLayout(game, 412f, 916f, damageCommander = commander, damageProgress = 1f)
        val up = board.targets.single { it.action == Action.UP }
        val down = board.targets.single { it.action == Action.DOWN }
        commands.activate(down)
        commands.activate(up, held = true)
        commands.activate(up)
        assertEquals(listOf(2 to -1, 2 to 1), changes)
        assertEquals(40, game.players.last().life)
        assertTrue(game.players.first().commanders.single().damage.isEmpty())
        assertNull(panel)
    }

    @Test
    fun tapAndHoldShareTheSameLifeCommand() {
        game = game.start().dismissOpeningRoll()
        val board = layout()
        commands.activate(board.targets.first { it.action == Action.UP })
        commands.activate(board.targets.first { it.action == Action.DOWN }, held = true)
        assertEquals(31, game.players.first().life)
        assertEquals(listOf(1 to 1, 1 to -10), changes)
        assertEquals(2, ticks)
        assertSame(board.seats.first(), layout(board).seats.first())
    }

    @Test
    fun draggingBackToTheInitialStopRestoresAutomaticSizing() {
        val board = layout()
        val handle = board.dividers.first()
        commands.arrange(board, handle, handle.at, Pt(206f, 10f))
        assertTrue(game.angles.isNotEmpty())
        commands.arrange(board, handle, handle.at, handle.at)
        assertTrue(game.angles.isEmpty())
        assertEquals(2, ticks)
    }
}
