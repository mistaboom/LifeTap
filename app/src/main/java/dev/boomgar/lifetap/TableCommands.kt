package dev.boomgar.lifetap

import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.model.Game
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
            Action.HUB -> if (!game.playing) change(game.start())
            Action.RESTART -> if (game.playing) show(Panel.Rematch)
            Action.DICE,
            Action.MENU -> Unit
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
            Action.REMOVE -> game.players.getOrNull(t.ray)?.let { change(game.removePlayer(it.id)) }
            Action.BACKGROUND -> Unit
            Action.PRESET_UP,
            Action.PRESET_DOWN -> {
                val next = game.stepStartingLife(up = t.action == Action.PRESET_UP)
                if (next != game) {
                    change(next)
                    feedback()
                }
            }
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
                if ((point - initial.board.center).length() < TableMetrics.hubClearance) return
                val active = game.angles.getOrNull(t.ray) ?: initial.board.angles[t.ray]
                val snapped = initial.board.drag(t.ray, point, active)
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
            else -> Unit
        }
    }

    fun drop(layout: TableLayout, commander: Int, point: Pt) {
        layout.dropRecipient(point)?.let { show(Panel.Damage(commander, it)) }
    }
}
