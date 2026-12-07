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
    COUNTER_VALUE,
    COUNTER_PICK,
    COUNTER_CUSTOM,
    COUNTER_CHAR,
    COUNTER_SAVE,
    COUNTER_CANCEL,
    COUNTER_UP,
    COUNTER_DOWN,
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
    val key: String = "",
) {
    val hitRadius
        get() =
            if (action == Action.DAMAGE_TOTAL) radius
            else max(TableMetrics.minimumHitRadius, radius)

    val extension
        get() =
            if (action == Action.COUNTER_VALUE || action == Action.DAMAGE_TOTAL)
                radius * TableMetrics.flagExtension
            else 0f

    // Project the actual touch shape onto each screen axis for accessibility bounds.
    private fun extent(along: Float) = hitRadius + abs(along) * extension

    val halfWidth
        get() = extent(direction(angle).x)

    val halfHeight
        get() = extent(direction(angle).y)

    fun distanceToSpine(point: Pt): Float {
        val offset = (point - at).rotate(-angle)
        return hypot(max(0f, abs(offset.x) - extension), offset.y)
    }

    fun contains(point: Pt) = distanceToSpine(point) <= hitRadius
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
            counters.keys.toList() == other.counters.keys.toList() &&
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
    private val keys = player.counters.keys.toList()
    private val closed =
        SeatPlacement(board, index, player, dividers)
            .layout(playing)
            .withDamageRow(
                board,
                index,
                if (playing) TableMetrics.playHubRadius else TableMetrics.setupHubRadius,
                rowIds,
                counterKeys = keys,
                dividers = if (playing) emptyList() else dividers,
            )
    private val open by
        lazy(LazyThreadSafetyMode.NONE) {
            if (playing) {
                val centered =
                    SeatPlacement(board, index, player, emptyList(), radius, closed)
                        .layout(true)
                        .withDamageRow(board, index, radius, rowIds, closed, keys)
                RingPlacement(board, index, closed, TableMetrics.playHubRadius, radius)
                    .fit(centered, minimumSize = 25f)
            } else {
                val centered =
                    SeatPlacement(board, index, player, emptyList(), radius)
                        .layout(false)
                        .withDamageRow(board, index, radius, rowIds, closed, keys)
                RingPlacement(board, index, closed, TableMetrics.setupHubRadius, radius)
                    .fit(centered)
            }
        }

    private val expanded by
        lazy(LazyThreadSafetyMode.NONE) {
            val centered =
                SeatPlacement(
                        board,
                        index,
                        player,
                        emptyList(),
                        outerRadius,
                        if (playing) open else null,
                    )
                    .layout(playing)
                    .withDamageRow(board, index, outerRadius, rowIds, open, keys)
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
    val counterMenu: CounterMenu? = null,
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
    private val fullRadius = min(TableMetrics.outerMenuRadius, min(width, height) * .40f)
    val outerProgress =
        if (
            counterMenu != null ||
                setupConfirmation ||
                (this.menuProgress == 1f &&
                    outer in listOf(Action.DICE, Action.RESTART, Action.PENCIL))
        )
            outerProgress.coerceIn(0f, 1f)
        else 0f
    // The quantity wheel needs only the first expansion. The symbol wheel also uses
    // part of the second, so each wedge has room for a fingertip.
    private val counterDepth =
        this.outerProgress * if (counterMenu?.key == null) TableMetrics.pickerDepth else 1f
    private val counterInner = counterDepth.coerceAtMost(1f)
    private val counterOuter = (counterDepth - 1f).coerceAtLeast(0f)
    val outerRadius =
        when {
            counterMenu != null ->
                ringRadius(
                    hub.radius + (expandedRadius - hub.radius) * counterInner,
                    fullRadius,
                    counterOuter,
                )
            setupConfirmation -> ringRadius(menuRadius, expandedRadius, this.outerProgress)
            else -> ringRadius(menuRadius, fullRadius, this.outerProgress)
        }
    val counterDial = counterMenu?.let { menu ->
        CounterDial(menu, game.players.first { it.id == menu.id }, board.center, outerRadius)
    }
    val outerButtons =
        if (this.outerProgress == 0f || counterMenu != null) emptyList()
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
    // Take the number from its resting position. Its path stays straight even as the
    // ring moves the rest of the seat to make room.
    val counterOrigin = counterMenu?.let { menu ->
        endpoints[game.players.indexOfFirst { it.id == menu.id }]
            .at(0f, 0f)
            .controls
            .firstOrNull(menu::selects)
    }
    val normalSeats = endpoints.map { endpoint ->
        if (counterMenu != null) endpoint.at(counterInner, counterOuter)
        else if (setupConfirmation) endpoint.at(this.outerProgress, 0f)
        else endpoint.at(this.menuProgress, this.outerProgress)
    }
    val damageSource = damageCommander?.let { id ->
        normalSeats.firstNotNullOfOrNull { seat ->
            seat.controls.find { it.action == Action.CROWN && it.commander == id }
        }
    }

    val seats =
        if (damageSource == null) normalSeats
        else
            normalSeats.mapIndexed { i, seat ->
                seat.linkTo(damageSource, board, i, damageProgress)
            }
    val scorePills = seats.map {
        if (!game.playing || damageSource != null) it.scorePill() else null
    }
    val targets =
        if (counterDial != null) counterDial.middle + counterDial.wedges
        else if (damageSource != null) seats.flatMap { it.controls }
        else if (this.menuProgress == 1f || setupConfirmation) menuButtons + outerButtons + hub
        else seats.flatMap { it.controls } + dividers + hub

    fun atCommanderLimit(t: Target) =
        (t.action == Action.MORE || t.action == Action.COMMANDERS) &&
            game.players.firstOrNull { it.id == t.id }?.commanders?.size == Game.MAX_COMMANDERS

    fun readOnly(t: Target) =
        t.action == Action.DAMAGE_TOTAL || (t.action == Action.COMMANDERS && atCommanderLimit(t))

    fun interactive(t: Target) =
        !readOnly(t) &&
            !atCommanderLimit(t) &&
            !(t.action == Action.COUNTER_SAVE && t.key.isBlank())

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
        counterDial?.let {
            return it.hit(point)
        }
        if (damageSource != null) {
            val index = board.hit(point)
            if (game.players[index].id == damageSource.id) return damageSource
            return seats[index].lifeTarget(point)
        }
        val distance = (point - board.center).length()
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
            .minByOrNull { it.distanceToSpine(point) - it.radius }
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
        return seat.lifeTarget(point)
    }

    // In both play modes the printed number splits the whole slice along its current rotation.
    private fun SeatLayout.lifeTarget(point: Pt): Target {
        val local = (point - number).rotate(-rotation)
        return controls.first { it.action == if (local.y < 0) Action.UP else Action.DOWN }
    }
}
