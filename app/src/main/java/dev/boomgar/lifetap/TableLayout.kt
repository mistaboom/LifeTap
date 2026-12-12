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
    THEMES,
    PICK_THEME,
    PREFERENCES,
    TOGGLE_ROTATION,
    TOGGLE_FIRST_ROLL,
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
    val checked: Boolean? = null,
) {
    val hitRadius
        get() = max(TableMetrics.minimumHitRadius, radius)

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
    hubRadius: Float,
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
                hubRadius,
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
                RingPlacement(board, index, closed, hubRadius, radius)
                    .fit(centered, minimumSize = 25f)
            } else {
                val centered =
                    SeatPlacement(board, index, player, emptyList(), radius)
                        .layout(false)
                        .withDamageRow(board, index, radius, rowIds, closed, keys)
                RingPlacement(board, index, closed, hubRadius, radius).fit(centered)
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
    val theme: TableTheme = LifeTapTheme.default,
    val preferences: TablePreferences = TablePreferences(),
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
    val dialScale = TableMetrics.dialScale(width, height)
    val hub = Target(Action.HUB, board.center, TableMetrics.hubRadius * dialScale)
    private val expandedRadius = TableMetrics.menuRadius * dialScale
    private val fullRadius = TableMetrics.outerMenuRadius * dialScale
    private val setupConfirmation = !game.playing && outer == Action.DISABLE
    val setupPicker = !game.playing && (outer == Action.THEMES || outer == Action.PREFERENCES)
    val outerProgress =
        if (
            counterMenu != null ||
                setupConfirmation ||
                setupPicker ||
                (this.menuProgress == 1f && outer in branches)
        )
            outerProgress.coerceIn(0f, 1f)
        else 0f

    // Seat fitting and drawing share the same two expansion stages. A two-ring picker
    // opens both bands together inside the available radius, keeping the hub fixed.
    private val depth =
        when {
            counterMenu != null -> this.outerProgress * if (counterMenu.editing) 1f else 2f
            setupPicker -> this.outerProgress * 2f
            setupConfirmation -> this.outerProgress
            else -> this.menuProgress + this.outerProgress
        }
    private val firstProgress = depth.coerceAtMost(1f)
    private val secondProgress = (depth - 1f).coerceAtLeast(0f)
    val menuRadius =
        ringRadius(
            hub.radius,
            expandedRadius,
            if (setupPicker) this.outerProgress else this.menuProgress,
        )
    val outerRadius =
        if (secondProgress > 0f) ringRadius(expandedRadius, fullRadius, secondProgress)
        else ringRadius(hub.radius, expandedRadius, firstProgress)

    // In setup the six palette previews still dismiss like the hub. A seventh wedge
    // gives access to preferences before the very first game.
    private val mainRing =
        when {
            setupPicker && this.outerProgress > 0f ->
                DialRing(hub.radius, menuRadius, board.center, theme.palette.size + 1, -90f) { i, at, size ->
                    Target(if (i == theme.palette.size) Action.PREFERENCES else Action.HUB, at, size)
                }
            this.menuProgress > 0f ->
                DialRing(hub.radius, menuRadius, board.center, branches.size, -90f) { i, at, size ->
                    Target(branches[i], at, size)
                }
            else -> null
        }

    private fun outwardRing(count: Int, button: (Int, Pt, Float, Float) -> Target) =
        DialRing(menuRadius, outerRadius, board.center, count, -90f) { i, at, size ->
            button(i, at, size, (180f + i * 360f / count) % 360f)
        }

    private val outerRing =
        when {
            this.outerProgress == 0f || counterMenu != null -> null
            outer == Action.PREFERENCES ->
                outwardRing(2) { i, at, size, angle ->
                    if (i == 0)
                        Target(
                            Action.TOGGLE_ROTATION,
                            at,
                            size,
                            angle = angle,
                            caption = "Rotate totals",
                            checked = preferences.rotateCommanderTotals,
                        )
                    else
                        Target(
                            Action.TOGGLE_FIRST_ROLL,
                            at,
                            size,
                            angle = angle,
                            caption = "Roll for first",
                            checked = preferences.rollForFirst,
                        )
                }
            outer == Action.THEMES ->
                outwardRing(LifeTapTheme.themes.size) { i, at, size, angle ->
                    val sample = LifeTapTheme.themes[i]
                    Target(
                        Action.PICK_THEME,
                        at,
                        size,
                        angle = angle,
                        key = sample.id,
                        caption = sample.name,
                    )
                }
            outer == Action.DICE ->
                outwardRing(Dice.sizes.size) { i, at, size, angle ->
                    val sides = Dice.sizes[i]
                    Target(
                        Action.ROLL_DIE,
                        at,
                        size,
                        angle = angle,
                        caption =
                            dieResult?.takeIf { it.sides == sides }?.value?.toString() ?: "d$sides",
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
                DialRing(menuRadius, outerRadius, board.center, 2, 0f) { i, at, size ->
                    Target(if (i == 0) confirm else Action.CANCEL, at, size)
                }
            }
        }
    val menuButtons = mainRing?.buttons.orEmpty().filterNot { it.action == Action.HUB }
    val outerButtons = outerRing?.buttons.orEmpty()

    val commanders: Map<Int, CommanderDisplay> =
        if (previous?.game?.players === game.players) previous.commanders
        else
            buildMap {
                for (owner in game.players) owner.commanders.forEachIndexed { index, commander ->
                    put(commander.id, CommanderDisplay(owner, commander, index + 1))
                }
            }

    val counterDial = counterMenu?.let { menu ->
        CounterDial(
            menu,
            game.players.first { it.id == menu.id },
            board.center,
            hub.radius,
            outerRadius,
            commanders[menu.commander],
        )
    }
    val rings = counterDial?.rings ?: listOfNotNull(mainRing, outerRing)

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
                    hub.radius,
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
    val normalSeats = endpoints.map { it.at(firstProgress, secondProgress) }
    val damageSource = damageCommander?.let { id ->
        normalSeats.firstNotNullOfOrNull { seat ->
            seat.controls.find { it.action == Action.CROWN && it.commander == id }
        }
    }

    val seats =
        if (damageSource == null) normalSeats
        else
            normalSeats.mapIndexed { i, seat ->
                seat.linkTo(damageSource, board, i, damageProgress, preferences.rotateCommanderTotals)
            }
    val scorePills = seats.map {
        if (!game.playing || damageSource != null) it.scorePill() else null
    }
    val targets =
        if (counterDial != null) counterDial.middle + counterDial.wedges
        else if (damageSource != null) seats.flatMap { it.controls }
        else if (this.menuProgress == 1f || setupConfirmation || setupPicker)
            menuButtons + outerButtons + hub
        else seats.flatMap { it.controls } + dividers + hub

    fun atCommanderLimit(t: Target) =
        (t.action == Action.MORE || t.action == Action.COMMANDERS) &&
            game.players.firstOrNull { it.id == t.id }?.commanders?.size == Game.MAX_COMMANDERS

    fun readOnly(t: Target) =
        (damageSource != null && t.action == Action.DAMAGE_TOTAL) ||
            (t.action == Action.COMMANDERS && atCommanderLimit(t))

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

    fun canHold(t: Target) =
        when (t.action) {
            Action.HUB -> !game.playing && outer == null && counterMenu == null
            Action.CROWN -> damageSource == null
            Action.UP,
            Action.DOWN,
            Action.COUNTER_UP,
            Action.COUNTER_DOWN -> true
            else -> false
        }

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
        if (distance <= hub.radius + if (rings.isEmpty()) 5f else 0f) return hub
        rings
            .firstOrNull { distance <= it.outer }
            ?.let {
                val button = it.nearest(point)
                return if (button.action == Action.HUB) hub else button
            }
        if (setupConfirmation || setupPicker) return Target(Action.BACKGROUND, point, 0f)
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

    companion object {
        val branches =
            listOf(Action.DICE, Action.RESTART, Action.THEMES, Action.PREFERENCES, Action.PENCIL)
    }
}
