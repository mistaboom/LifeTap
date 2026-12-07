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
    DICE,
    RESTART,
    MENU,
    ADD,
    REMOVE,
    DIVIDER,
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

    // Project the actual touch shape onto each screen axis for accessibility bounds.
    private fun extent(along: Float) = hitRadius + abs(along) * extension

    val halfWidth
        get() = extent(direction(angle).x)

    val halfHeight
        get() = extent(direction(angle).y)

    fun contains(point: Pt): Boolean {
        val offset = (point - at).rotate(-angle)
        return hypot(max(0f, abs(offset.x) - extension), offset.y) <= hitRadius
    }
}

internal data class SeatLayout(
    val number: Pt,
    val size: Float,
    val rotation: Float,
    val controls: List<Target>,
)

private fun Pt.toward(other: Pt, progress: Float) = this + (other - this) * progress

/** Retain both fitted arrangements. Animation frames interpolate coordinates only. */
private class SeatEndpoints(
    board: Board,
    index: Int,
    player: Player,
    dividers: List<Target>,
    playing: Boolean,
    radius: Float,
) {
    private val closed = SeatPlacement(board, index, player, dividers).layout(playing)
    private val open by
        lazy(LazyThreadSafetyMode.NONE) {
            SeatPlacement(board, index, player, emptyList(), radius, closed).layout(playing = true)
        }

    fun at(progress: Float): SeatLayout {
        if (progress <= 0f) return closed
        if (progress >= 1f) return open
        return closed.copy(
            number = closed.number.toward(open.number, progress),
            size = closed.size + (open.size - closed.size) * progress,
            controls =
                closed.controls.mapIndexed { i, start ->
                    val end = open.controls[i]
                    start.copy(
                        at = start.at.toward(end.at, progress),
                        radius = start.radius + (end.radius - start.radius) * progress,
                    )
                },
        )
    }
}

/** All distances are dp. Drawing, accessibility and pointer dispatch share these targets. */
internal class TableLayout(
    val game: Game,
    width: Float,
    height: Float,
    previous: TableLayout? = null,
    menuProgress: Float = 0f,
) {
    val menuProgress = if (game.playing) menuProgress.coerceIn(0f, 1f) else 0f
    val board: Board =
        previous?.board?.takeIf {
            it.width == width &&
                it.height == height &&
                previous.game.players.size == game.players.size &&
                previous.game.angles == game.angles
        } ?: Board(width, height, game.players.size, game.angles)
    private val dividerButtons = board.ends.indices.flatMap(::divider)
    val dividers = if (game.playing) emptyList() else dividerButtons
    val hub =
        Target(
            Action.HUB,
            board.center,
            if (game.playing) TableMetrics.playHubRadius else TableMetrics.setupHubRadius,
        )

    private val expandedRadius = min(TableMetrics.menuRadius, min(width, height) * .28f)
    val menuRadius = hub.radius + (expandedRadius - hub.radius) * this.menuProgress
    val menuButtons =
        if (this.menuProgress == 0f) emptyList()
        else {
            val ring =
                TableMetrics.menuRing * expandedRadius / TableMetrics.menuRadius * this.menuProgress
            listOf(Action.DICE, Action.RESTART, Action.MENU).mapIndexed { index, action ->
                Target(
                    action,
                    board.center + direction(-90f + index * 120f) * ring,
                    TableMetrics.menuButtonRadius,
                )
            }
        }

    // Cache by the two bounding rays. A drag only changes the adjoining seats.
    private val endpoints: List<SeatEndpoints> =
        game.players.mapIndexed { i, p ->
            if (
                previous != null &&
                    previous.board.width == width &&
                    previous.board.height == height &&
                    previous.game.players.size == game.players.size &&
                    previous.board.sectors[i].polygon == board.sectors[i].polygon &&
                    previous.game.playing == game.playing &&
                    previous.game.players[i].copy(life = p.life) == p
            )
                previous.endpoints[i]
            else
                SeatEndpoints(
                    board,
                    i,
                    p,
                    dividerButtons.filter {
                        it.ray == i || it.ray == (i + 1) % game.players.size
                    },
                    game.playing,
                    expandedRadius,
                )
        }
    val seats = endpoints.map { it.at(this.menuProgress) }
    val targets =
        if (this.menuProgress == 1f) menuButtons + hub
        else seats.flatMap { it.controls } + dividers + hub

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
                (point - board.center).length() <= menuRadius
        )
            return null
        return game.players[board.hit(point)].id
    }

    fun hit(point: Pt): Target {
        val distance = (point - board.center).length()
        if (distance <= hub.radius + if (menuProgress > 0f) 0f else 5f) return hub
        if (menuProgress > 0f && distance <= menuRadius) {
            // The three icons share a ring. Their perpendicular bisectors are the painted spokes.
            return menuButtons.minBy { (point - it.at).length() }
        }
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
