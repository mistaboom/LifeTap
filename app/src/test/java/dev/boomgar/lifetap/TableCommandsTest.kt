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
