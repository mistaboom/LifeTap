package dev.boomgar.lifetap

import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.model.Game
import dev.boomgar.lifetap.model.Shift
import kotlin.math.roundToInt

/** Touch, keyboard and accessibility use the same commands. Android owns timing and feedback. */
internal class TableCommands(
    private val current: () -> Game,
    private val change: (Game) -> Unit,
    private val show: (Panel) -> Unit,
    private val feedback: () -> Unit,
    private val lifeChanged: (Int, Int) -> Unit,
) {
    fun activate(t: Target, held: Boolean = false) {
        val game = current()
        when (t.action) {
            Action.HUB -> if (game.playing) show(Panel.Menu) else change(game.start())
            Action.UP,
            Action.DOWN -> {
                val amount = if (held) 10 else 1
                val delta = if (t.action == Action.UP) amount else -amount
                change(game.adjustLife(t.id, delta))
                lifeChanged(t.id, delta)
                feedback()
            }
            Action.ROTATE -> change(game.update(t.id) { it.withRotation(it.rotation + 45) })
            Action.ADD -> change(game.addPlayer(t.ray))
            Action.REMOVE -> show(Panel.Remove(t.ray))
            Action.NUMBER -> show(Panel.Seat(t.id))
            Action.MORE -> change(game.addCommander(t.id))
            Action.LESS -> {
                val seat = game.players.first { it.id == t.id }
                if (seat.commanders.size > 1)
                    change(game.removeCommander(t.id, seat.commanders.lastIndex))
                else show(Panel.Disable)
            }
            Action.COMMANDERS -> show(Panel.Commanders(t.id))
            Action.CROWN -> show(Panel.CommanderInfo(t.id, t.commander))
            Action.COUNTERS -> show(Panel.Counters(t.id))
            Action.DIVIDER -> Unit
        }
    }

    /** Measure from the original touch so a snapped layout cannot move its own pivot. */
    fun arrange(initial: TableLayout, t: Target, start: Pt, point: Pt) {
        val game = current()
        if (game.playing) return
        when (t.action) {
            Action.ADD,
            Action.REMOVE,
            Action.DIVIDER -> {
                val snapped = initial.board.drag(t.ray, point)
                val angles =
                    snapped.takeUnless { it == initial.board.angles } ?: initial.game.angles
                if (angles != game.angles) {
                    change(game.copy(angles = angles))
                    feedback()
                }
            }
            Action.ROTATE -> {
                val seat = initial.seat(t.id)
                if ((point - seat.number).length() < 14f) return
                val angle =
                    seat.rotation + (point - seat.number).angle() - (start - seat.number).angle()
                val snapped = ((angle / 15f).roundToInt() * 15).mod(360)
                if (snapped != game.players.first { it.id == t.id }.rotation) {
                    change(game.update(t.id) { it.withRotation(snapped) })
                    feedback()
                }
            }
            Action.NUMBER,
            Action.COUNTERS,
            Action.COMMANDERS,
            Action.MORE,
            Action.LESS -> {
                val seat = initial.seat(t.id)
                val delta = (point - start).rotate(-seat.rotation)
                val number = t.action == Action.NUMBER
                val old = if (number) seat.numberShift else seat.toolsShift
                val next = Shift(old.x + delta.x, old.y + delta.y)
                change(
                    game.update(t.id) {
                        if (number) it.copy(number = next) else it.copy(tools = next)
                    }
                )
            }
            else -> Unit
        }
    }

    fun drop(layout: TableLayout, commander: Int, point: Pt) {
        layout.dropRecipient(point)?.let { show(Panel.Damage(commander, it)) }
    }
}
