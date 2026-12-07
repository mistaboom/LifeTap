package dev.boomgar.lifetap

import dev.boomgar.lifetap.geometry.*
import dev.boomgar.lifetap.model.*
import kotlin.math.*

internal fun Pt.rotate(angle: Float): Pt {
    val u = direction(angle)
    return Pt(x * u.x - y * u.y, x * u.y + y * u.x)
}

internal enum class Action {
    BACKGROUND,
    HUB,
    ADD,
    REMOVE,
    DIVIDER,
    NUMBER,
    PRESET_UP,
    PRESET_DOWN,
    ROTATE,
    MORE,
    LESS,
    COMMANDERS,
    CROWN,
    COUNTERS,
    UP,
    DOWN,
}

internal data class Target(
    val action: Action,
    val at: Pt,
    val radius: Float,
    val id: Int = -1,
    val commander: Int = -1,
    val angle: Float = 0f,
    val caption: String = "",
    val ray: Int = -1,
) {
    val hitRadius
        get() = max(TableMetrics.minimumHitRadius, radius)

    private val extension
        get() = if (action == Action.COUNTERS && caption.isNotEmpty()) radius * .7f else 0f

    private val numberHeight
        get() = max(TableMetrics.minimumHitRadius, radius * TableMetrics.numberHitAspect)

    // Project the actual touch shape onto each screen axis for accessibility bounds.
    private fun extent(along: Float, across: Float) =
        if (action == Action.NUMBER) abs(along) * hitRadius + abs(across) * numberHeight
        else hitRadius + abs(along) * extension

    val halfWidth
        get() = direction(angle).let { extent(it.x, it.y) }

    val halfHeight
        get() = direction(angle).let { extent(it.y, it.x) }

    fun contains(point: Pt): Boolean {
        val offset = (point - at).rotate(-angle)
        if (action == Action.NUMBER)
            return abs(offset.x) <= hitRadius && abs(offset.y) <= numberHeight
        return hypot(max(0f, abs(offset.x) - extension), offset.y) <= hitRadius
    }
}

internal data class SeatLayout(
    val number: Pt,
    val size: Float,
    val rotation: Float,
    val controls: List<Target>,
)

/** All distances are dp. Drawing, accessibility and pointer dispatch share these targets. */
internal class TableLayout(
    val game: Game,
    width: Float,
    height: Float,
    previous: TableLayout? = null,
    val editingSeat: Int? = null,
) {
    val board = Board(width, height, game.players.size, game.angles)
    private val dividerButtons = board.ends.indices.flatMap(::divider)
    val dividers = if (game.playing) emptyList() else dividerButtons
    val hub =
        Target(
            Action.HUB,
            board.center,
            if (game.playing) TableMetrics.playHubRadius else TableMetrics.setupHubRadius,
        )

    // Cache by the two bounding rays. A drag only changes the adjoining seats.
    val seats: List<SeatLayout> =
        game.players.mapIndexed { i, p ->
            val editing = editingSeat == p.id
            if (
                previous != null &&
                    previous.board.width == width &&
                    previous.board.height == height &&
                    previous.game.players.size == game.players.size &&
                    previous.board.sectors[i].polygon == board.sectors[i].polygon &&
                    previous.game.playing == game.playing &&
                    (previous.editingSeat == p.id) == editing &&
                    previous.game.players[i].copy(life = p.life) == p
            )
                previous.seats[i]
            else
                SeatPlacement(
                        board,
                        i,
                        p,
                        dividerButtons.filter {
                            it.ray == i || it.ray == (i + 1) % game.players.size
                        },
                    )
                    .layout(game.playing, editing)
        }
    val targets = seats.flatMap { it.controls } + dividers + hub

    private fun divider(i: Int): List<Target> {
        val v = board.ends[i] - board.center
        val actions = buildList {
            if (game.players.size > Game.MIN_PLAYERS) add(Action.REMOVE)
            if (game.players.size < Game.MAX_PLAYERS) add(Action.ADD)
        }
        val distance = v.length() * TableMetrics.dividerPosition
        return actions.mapIndexed { j, a ->
            val offset = (j - (actions.size - 1) / 2f) * TableMetrics.controlStep
            Target(
                a,
                board.center + v * ((distance + offset) / v.length()),
                TableMetrics.dividerRadius,
                ray = i,
            )
        }
    }

    fun seat(id: Int) = seats[game.players.indexOfFirst { it.id == id }]

    fun dropRecipient(point: Pt): Int? {
        if (
            point.x !in 0f..board.width ||
                point.y !in 0f..board.height ||
                (point - board.center).length() <= hub.radius
        )
            return null
        return game.players[board.hit(point)].id
    }

    fun hit(point: Pt): Target {
        if ((point - board.center).length() <= hub.radius + 5f) return hub
        val index = board.hit(point)
        val seat = seats[index]
        if (!game.playing) {
            dividers
                .minByOrNull { (point - it.at).length() }
                ?.let {
                    if ((point - it.at).length() < TableMetrics.dividerHitRadius) return it
                }
        }
        seat.controls
            .filter { it.action != Action.UP && it.action != Action.DOWN }
            .filter { it.contains(point) }
            .minByOrNull { (point - it.at).length() }
            ?.let {
                return it
            }
        if (!game.playing) {
            val d = point - board.center
            board.ends.forEachIndexed { i, end ->
                val v = end - board.center
                if (
                    (d - v * (d.dot(v) / v.dot(v)).coerceIn(0f, 1f)).length() <
                        TableMetrics.dividerDragRadius
                )
                    return Target(Action.DIVIDER, point, TableMetrics.dividerDragRadius, ray = i)
            }
            return Target(Action.BACKGROUND, point, 0f)
        }
        // The whole slice follows the printed digits, including taps far from the signs.
        val local = (point - seat.number).rotate(-seat.rotation)
        return seat.controls.first { it.action == if (local.y < 0) Action.UP else Action.DOWN }
    }
}
