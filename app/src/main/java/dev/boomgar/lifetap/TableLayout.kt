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
    CONFIRM,
    DISABLE,
    CONFIRM_DISABLE,
    CANCEL,
    ROLL_DIE,
    EDIT_LAYOUT,
    PENCIL,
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
    DAMAGE_TOTAL,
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
    val sides: Int = 0,
) {
    val hitRadius
        get() =
            if (action == Action.DAMAGE_TOTAL) radius
            else max(TableMetrics.minimumHitRadius, radius)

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

internal data class CommanderDisplay(val owner: Player, val commander: Commander, val number: Int)

internal data class SeatLayout(
    val number: Pt,
    val size: Float,
    val rotation: Float,
    val controls: List<Target>,
)

// Damage, casts and life can change on every tap without moving a single control.
private fun Player.sameControls(other: Player): Boolean =
    this === other ||
        (id == other.id &&
            rotation == other.rotation &&
            counters == other.counters &&
            pinned == other.pinned &&
            commanders.size == other.commanders.size &&
            commanders.indices.all { commanders[it].id == other.commanders[it].id })

private fun Pt.toward(other: Pt, progress: Float) = this + (other - this) * progress

/** Retain all three fitted arrangements. Animation frames interpolate coordinates only. */
private class SeatEndpoints(
    board: Board,
    index: Int,
    player: Player,
    dividers: List<Target>,
    playing: Boolean,
    radius: Float,
    outerRadius: Float,
    rowIds: List<Int>,
) {
    private val closed =
        SeatPlacement(board, index, player, dividers)
            .layout(playing)
            .withDamageRow(board, index, TableMetrics.playHubRadius, rowIds)
    private val open by
        lazy(LazyThreadSafetyMode.NONE) {
            if (playing) {
                val centered =
                    SeatPlacement(board, index, player, emptyList(), radius, closed)
                        .layout(true)
                        .withDamageRow(board, index, radius, rowIds, closed)
                RingPlacement(board, index, closed, TableMetrics.playHubRadius, radius)
                    .fit(centered, minimumSize = 25f)
            } else {
                val centered =
                    SeatPlacement(board, index, player, emptyList(), radius).layout(false)
                RingPlacement(board, index, closed, TableMetrics.setupHubRadius, radius)
                    .fit(centered)
            }
        }

    private val expanded by
        lazy(LazyThreadSafetyMode.NONE) {
            val centered =
                SeatPlacement(board, index, player, emptyList(), outerRadius, open)
                    .layout(true)
                    .withDamageRow(board, index, outerRadius, rowIds, open)
            RingPlacement(board, index, open, radius, outerRadius).fit(centered)
        }

    fun at(progress: Float, outerProgress: Float): SeatLayout =
        when {
            progress <= 0f -> closed
            outerProgress > 0f -> open.toward(expanded, outerProgress)
            else -> closed.toward(open, progress)
        }

    private fun SeatLayout.toward(other: SeatLayout, progress: Float): SeatLayout {
        if (progress >= 1f) return other
        return copy(
            number = number.toward(other.number, progress),
            size = size + (other.size - size) * progress,
            controls =
                controls.mapIndexed { i, start ->
                    val end = other.controls[i]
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
    val outer: Action? = null,
    outerProgress: Float = 0f,
    val dieResult: DieResult? = null,
    val damageCommander: Int? = null,
    val damageProgress: Float = 0f,
    val partnerOffsets: Map<Int, Int> = emptyMap(),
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
            listOf(Action.DICE, Action.RESTART, Action.MENU, Action.PENCIL).mapIndexed {
                index,
                action ->
                Target(
                    action,
                    board.center + direction(-90f + index * 90f) * ring,
                    TableMetrics.menuButtonRadius,
                )
            }
        }

    private val setupConfirmation = !game.playing && outer == Action.DISABLE
    private val fullRadius =
        if (game.playing) min(TableMetrics.outerMenuRadius, min(width, height) * .40f)
        else expandedRadius
    val outerProgress =
        if (
            setupConfirmation ||
                (this.menuProgress == 1f &&
                    outer in listOf(Action.DICE, Action.RESTART, Action.PENCIL))
        )
            outerProgress.coerceIn(0f, 1f)
        else 0f
    val outerRadius = ringRadius(menuRadius, fullRadius, this.outerProgress)
    val outerButtons =
        if (this.outerProgress == 0f) emptyList()
        else {
            val ring = (menuRadius + outerRadius) / 2f
            fun button(action: Action, degrees: Float) =
                Target(
                    action,
                    board.center + direction(degrees) * ring,
                    TableMetrics.menuButtonRadius,
                )
            when (outer) {
                Action.DICE ->
                    Dice.sizes.mapIndexed { index, sides ->
                        val angle = -90f + index * 360f / Dice.sizes.size
                        button(Action.ROLL_DIE, angle)
                            .copy(
                                angle = (angle + 270f) % 360f,
                                caption =
                                    dieResult?.takeIf { it.sides == sides }?.value?.toString()
                                        ?: "d$sides",
                                sides = sides,
                            )
                    }
                else -> {
                    val confirm =
                        when (outer) {
                            Action.DISABLE -> Action.CONFIRM_DISABLE
                            Action.PENCIL -> Action.EDIT_LAYOUT
                            else -> Action.CONFIRM
                        }
                    listOf(button(confirm, 0f), button(Action.CANCEL, 180f))
                }
            }
        }

    val commanders: Map<Int, CommanderDisplay> =
        if (previous?.game?.players === game.players) previous.commanders
        else
            buildMap {
                for (owner in game.players) owner.commanders.forEachIndexed { index, commander ->
                    put(commander.id, CommanderDisplay(owner, commander, index + 1))
                }
            }

    // Keep a zero for the selected source while dealing damage. This makes the first hit
    // and corrections through zero update only a number, without moving any controls.
    private val rowIds =
        game.players.map { player ->
            if (!game.playing) emptyList()
            else
                commanders.values
                    .filter { entry ->
                        (entry.commander.damage[player.id] ?: 0) > 0 ||
                            (entry.commander.id == damageCommander && player.id != entry.owner.id)
                    }
                    .map { it.commander.id }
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
                    previous.rowIds[i] == rowIds[i] &&
                    previous.game.players[i].sameControls(p)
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
                    fullRadius,
                    rowIds[i],
                )
        }
    val normalSeats = endpoints.mapIndexed { i, endpoint ->
        val seat =
            if (setupConfirmation) endpoint.at(this.outerProgress, 0f)
            else endpoint.at(this.menuProgress, this.outerProgress)
        val player = game.players[i]
        seat.showPair(player, partnerOffsets[player.id] ?: 0)
    }
    val damageSource = damageCommander?.let { id ->
        normalSeats.firstNotNullOfOrNull { seat ->
            seat.controls.find { it.action == Action.CROWN && it.commander == id }
        }
    }

    // Damage belongs to a player. When that player has partners, one connection to the
    // nearest visible crown represents the whole seat. Switching pages never changes damage.
    val receivingCrowns =
        damageSource
            ?.let { source ->
                normalSeats.mapIndexedNotNull { index, seat ->
                    if (game.players[index].id == source.id) null
                    else
                        seat.controls
                            .filter { it.action == Action.CROWN }
                            .minByOrNull { (it.at - source.at).length() }
                }
            }
            .orEmpty()

    val seats =
        if (damageSource == null) normalSeats
        else
            normalSeats.mapIndexed { i, seat ->
                val receiving = receivingCrowns.find { it.id == game.players[i].id }
                seat.linkTo(damageSource, board.sectors[i].polygon, receiving, damageProgress)
            }
    private val readouts = normalSeats.map { seat ->
        seat.controls.filter { it.action == Action.DAMAGE_TOTAL || it.action == Action.COUNTERS }
    }
    val scorePills = seats.map {
        if (!game.playing || damageSource != null) it.scorePill() else null
    }
    val targets =
        if (damageSource != null) seats.flatMap { it.controls } + readouts.flatten()
        else if (this.menuProgress == 1f || setupConfirmation) menuButtons + outerButtons + hub
        else seats.flatMap { it.controls } + dividers + hub

    fun readOnly(t: Target) =
        t.action == Action.DAMAGE_TOTAL || (damageSource != null && t.action == Action.COUNTERS)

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

    fun hit(point: Pt): Target {
        val distance = (point - board.center).length()
        if (damageSource != null) {
            val index = board.hit(point)
            val seat = seats[index]
            readouts[index]
                .filter { it.contains(point) }
                .minByOrNull { (point - it.at).length() }
                ?.let {
                    return it
                }
            if (game.players[index].id == damageSource.id) return damageSource
            // Only the pill and its signs deal damage.
            if (
                scorePills[index]?.contains(point) == true ||
                    seat.controls.any { it.contains(point) }
            )
                return seat.lifeTarget(point)
            return Target(Action.BACKGROUND, point, 0f)
        }
        if (distance <= hub.radius + if (menuProgress > 0f || setupConfirmation) 0f else 5f)
            return hub
        if (menuProgress > 0f && distance <= menuRadius) {
            // The icons share a ring. Their perpendicular bisectors are the painted spokes.
            return menuButtons.minBy { (point - it.at).length() }
        }
        if (distance <= outerRadius && outerButtons.isNotEmpty()) {
            return outerButtons.minBy { (point - it.at).length() }
        }
        if (setupConfirmation) return Target(Action.BACKGROUND, point, 0f)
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
        return seat.lifeTarget(point)
    }

    private fun SeatLayout.lifeTarget(point: Pt): Target {
        val local = (point - number).rotate(-rotation)
        return controls.first { it.action == if (local.y < 0) Action.UP else Action.DOWN }
    }
}
