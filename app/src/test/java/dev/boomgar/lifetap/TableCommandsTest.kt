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

    @Test
    fun setupNumberDoesNotOpenADialogAndPresetStepsAreShared() {
        val number = Target(Action.NUMBER, Pt(0f, 0f), 24f, id = game.players.first().id)
        commands.activate(number)
        assertNull(panel)
        commands.activate(number.copy(action = Action.PRESET_UP))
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
            assertFalse(game.players[ray].id in players.map { it.id })
            commands.activate(
                layout().dividers.first { it.action == Action.REMOVE && it.ray == ray }
            )
            assertNull(panel)
            assertEquals(players, game.players)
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
    fun highlightAndDropAgreeEvenAtTheHubAndOutsideTheBoard() {
        game = game.start()
        val board = layout()
        val commander = game.players.first().commanders.single().id
        for (point in listOf(board.hub.at, Pt(-2f, 30f), Pt(200f, 920f))) {
            assertNull(board.dropRecipient(point))
            commands.drop(board, commander, point)
            assertNull(panel)
        }
        val point = board.seats.last().number
        commands.drop(board, commander, point)
        assertEquals(Panel.Damage(commander, requireNotNull(board.dropRecipient(point))), panel)
    }

    @Test
    fun tapAndHoldShareTheSameLifeCommand() {
        game = game.start()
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
