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
    fun needsDisableConfirmation(t: Target): Boolean {
        val game = current()
        return !game.playing &&
            (t.action == Action.LESS || t.action == Action.COMMANDERS) &&
            game.players.find { it.id == t.id }?.commanders?.size == 1
    }

    fun activate(t: Target, held: Boolean = false, rollForFirst: Boolean = true) {
        val game = current()
        when (t.action) {
            Action.HUB -> if (!game.playing) change(game.start(rollForFirst = rollForFirst))
            Action.CONFIRM ->
                if (game.playing) change(game.newGame().start(rollForFirst = rollForFirst))
            Action.EDIT_LAYOUT -> if (game.playing) change(game.edit())
            Action.CONFIRM_DISABLE -> if (!game.playing) change(game.disableCommanders())
            Action.DAMAGE_TOTAL,
            Action.DISABLE,
            Action.DICE,
            Action.PENCIL,
            Action.RESTART,
            Action.ROLL_DIE,
            Action.CANCEL,
            Action.PREFERENCES,
            Action.TOGGLE_ROTATION,
            Action.TOGGLE_FIRST_ROLL,
            Action.THEMES,
            Action.PICK_THEME -> Unit
            Action.UP,
            Action.DOWN -> {
                val amount = if (held) 10 else 1
                val delta = if (t.action == Action.UP) amount else -amount
                val next =
                    if (t.commander >= 0) game.adjustCommanderLife(t.commander, t.id, delta)
                    else game.adjustLife(t.id, delta)
                if (next == game) return
                val applied =
                    next.players.first { it.id == t.id }.life -
                        game.players.first { it.id == t.id }.life
                change(next)
                lifeChanged(t.id, applied)
                feedback()
            }
            Action.ROTATE -> change(game.update(t.id) { it.withRotation(it.rotation + 45) })
            Action.ADD -> change(game.addPlayer())
            Action.REMOVE -> change(game.removePlayer())
            Action.BACKGROUND -> Unit
            Action.PRESET_UP,
            Action.PRESET_DOWN -> {
                val next = game.stepStartingLife(up = t.action == Action.PRESET_UP)
                if (next != game) {
                    change(next)
                    feedback()
                }
            }
            Action.MORE -> if (!game.playing) change(game.addCommander(t.id))
            Action.LESS -> {
                val seat = game.players.find { it.id == t.id } ?: return
                if (!game.playing && seat.commanders.size > 1)
                    change(game.removeCommander(t.id, seat.commanders.lastIndex))
            }
            Action.COMMANDERS -> {
                val seat = game.players.find { it.id == t.id } ?: return
                if (!game.playing && seat.commanders.isEmpty()) change(game.addCommander(t.id))
            }
            Action.CROWN -> if (held) show(Panel.CommanderInfo(t.id, t.commander))
            Action.COUNTER_PICK,
            Action.COUNTER_SAVE,
            Action.COUNTER_UP,
            Action.COUNTER_DOWN -> {
                val amount = if (held) 10 else 1
                val delta = if (t.action == Action.COUNTER_DOWN) -amount else amount
                val next =
                    if (t.commander >= 0) game.adjustDamage(t.commander, t.id, delta)
                    else game.adjustCounter(t.id, t.key, delta)
                if (next != game) {
                    change(next)
                    feedback()
                }
            }
            Action.COUNTERS,
            Action.COUNTER_VALUE,
            Action.COUNTER_CUSTOM,
            Action.COUNTER_CHAR,
            Action.COUNTER_CANCEL -> Unit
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
}
