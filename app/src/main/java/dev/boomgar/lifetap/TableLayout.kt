package dev.boomgar.lifetap

import dev.boomgar.lifetap.geometry.*
import dev.boomgar.lifetap.model.*
import kotlin.math.*

internal fun Pt.rotate(angle: Float): Pt {
    val u = direction(angle)
    return Pt(x * u.x - y * u.y, x * u.y + y * u.x)
}

internal enum class Action {
    HUB,
    ADD,
    REMOVE,
    DIVIDER,
    NUMBER,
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
        get() = max(22f, radius)

    private val extension
        get() = if (action == Action.COUNTERS && caption.isNotEmpty()) radius * .7f else 0f

    val halfWidth
        get() = hitRadius + abs(direction(angle).x) * extension

    val halfHeight
        get() = hitRadius + abs(direction(angle).y) * extension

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
    val numberShift: Pt,
    val toolsShift: Pt,
)

/** All distances are dp. Drawing, accessibility and pointer dispatch share these targets. */
internal class TableLayout(
    val game: Game,
    width: Float,
    height: Float,
    previous: TableLayout? = null,
) {
    val board = Board(width, height, game.players.size, game.angles)
    // Life taps only change the text. Keep the fitted rectangles and hit targets.
    val seats: List<SeatLayout> =
        game.players.mapIndexed { i, p ->
            if (
                previous != null &&
                    previous.board.width == width &&
                    previous.board.height == height &&
                    previous.board.angles == board.angles &&
                    previous.game.playing == game.playing &&
                    previous.game.players[i].copy(life = p.life) == p
            )
                previous.seats[i]
            else place(i, p)
        }
    val dividers = if (game.playing) emptyList() else board.ends.indices.flatMap(::divider)
    val hub = Target(Action.HUB, board.center, if (game.playing) 32f else 39f)
    val targets = seats.flatMap { it.controls } + dividers + hub

    // Choose a compact row for seats along a long edge, or a stack for end seats.
    private data class Pattern(val w: Float, val h: Float, val wide: Boolean, val split: Boolean)

    private fun place(index: Int, p: Player): SeatLayout {
        val sector = board.sectors[index]
        val angle = p.rotation.toFloat()
        // Keep the top-center camera clear without shrinking the two side seats.
        val topInset =
            if (listOf(-22f, 22f).all { board.hit(Pt(board.center.x + it, 1f)) == index }) 38f
            else 0f
        val options =
            listOf(
                Pattern(326f, 176f, true, true),
                Pattern(222f, 264f, false, false),
                Pattern(166f, 306f, false, true),
            )
        val (pattern, box) =
            options
                .map { it to sector.fit(angle, it.w / it.h, 10f, 42f, topInset) }
                .maxBy { (shape, area) -> area.width / shape.w }
        val s = (box.width / pattern.w).coerceIn(.35f, 1.65f)
        val unit = min(s, 1.14f)
        val r = 21f * unit
        val play = game.playing
        fun project(x: Float, y: Float) = box.center + Pt(x, y).rotate(angle)
        // Keep dragged objects in their own wedge, even after a divider changes.
        fun shifted(
            base: Pt,
            shift: Shift,
            halfWidth: Float,
            halfHeight: Float,
            clear: (Pt) -> Boolean,
        ): Pt {
            val delta = Pt(shift.x, shift.y).rotate(angle)
            if (delta.length() < .1f) return base
            val corners =
                listOf(-1f, 1f).flatMap { x ->
                    listOf(-1f, 1f).map { y ->
                        Pt(x * halfWidth, y * halfHeight).rotate(angle)
                    }
                }
            fun fits(q: Pt): Boolean {
                val hub = (board.center - q).rotate(-angle)
                if (hypot(max(0f, abs(hub.x) - halfWidth), max(0f, abs(hub.y) - halfHeight)) < 44f)
                    return false
                return clear(q) &&
                    corners.all {
                        val a = q + it
                        a.x in 5f..(board.width - 5f) &&
                            a.y in (5f + topInset)..(board.height - 5f) &&
                            board.hit(a) == index
                    }
            }
            if (fits(base + delta)) return base + delta
            var low = 0f
            var high = 1f
            repeat(12) {
                val mid = (low + high) / 2
                if (fits(base + delta * mid)) low = mid else high = mid
            }
            return base + delta * low
        }
        // Face opposing seats symmetrically. Use spare room along the long edge
        // to bring the total toward the middle and keep tools near the rim.
        val axis = direction(angle)
        val side =
            if (abs(axis.y) > .5f && axis.y * (sector.center.y - board.center.y) < 0) -1f else 1f
        val slide =
            if (pattern.wide) {
                val desired = (sector.center - project(-66f * s * side, 0f)).dot(axis)
                shifted(box.center, Shift(desired, 0f), 160f * s, 84f * s) { true } - box.center
            } else Pt(0f, 0f)
        val origin =
            if (pattern.wide) project(-66f * s * side, 0f) + slide
            else project(0f, if (pattern.split) -59f * s else -35f * s)
        val base = if (pattern.wide) project(90f * s * side, 0f) + slide else project(0f, 94f * s)
        val toolWidth = (if (pattern.split) 66f else 102f) * unit
        val toolHeight = if (pattern.split) 44f * unit else r
        fun separate(number: Pt, tools: Pt): Boolean {
            val gap = (number - tools).rotate(-angle)
            return abs(gap.x) >= toolWidth + 70f * s || abs(gap.y) >= toolHeight + 80f * s
        }
        val number = shifted(origin, p.number, 70f * s, 80f * s) { separate(it, base) }
        val tools = shifted(base, p.tools, toolWidth, toolHeight) { separate(number, it) }
        val controls = mutableListOf<Target>()
        fun add(a: Action, at: Pt, rad: Float = r, commander: Int = -1, text: String = "") {
            controls += Target(a, at, rad, p.id, commander, angle, text)
        }
        fun above(y: Float) = number + Pt(0f, y * s).rotate(angle)
        if (play) {
            add(Action.UP, above(-67f))
            add(Action.DOWN, above(67f))
        } else {
            add(Action.NUMBER, number, 48f * s)
            add(Action.ROTATE, above(-66f))
        }
        val crowns = p.commanders
        val top = mutableListOf<Triple<Action, Int, String>>()
        if (!play) {
            if (crowns.isNotEmpty()) top += Triple(Action.LESS, -1, "")
            top +=
                Triple(Action.COMMANDERS, -1, if (crowns.size > 1) crowns.size.toString() else "")
            top += Triple(Action.MORE, -1, "")
        } else {
            crowns.take(2).forEachIndexed { i, c ->
                top += Triple(Action.CROWN, c.id, if (crowns.size > 1) (i + 1).toString() else "")
            }
            if (crowns.size > 2) top += Triple(Action.COMMANDERS, -1, "+")
        }
        val pin = p.visibleCounter
        val badge =
            if (pin == null) "" else CounterCatalog.resolve(pin).badge(p.counters.getValue(pin))
        val counters = Triple(Action.COUNTERS, -1, badge)
        fun row(items: List<Triple<Action, Int, String>>, y: Float) {
            val widths = items.map {
                if (it.first == Action.COUNTERS && badge.isNotEmpty()) 72f else 44f
            }
            var x = -widths.sum() / 2
            items.forEachIndexed { i, (action, arg, caption) ->
                val at = tools + Pt((x + widths[i] / 2) * unit, y * unit).rotate(angle)
                add(action, at, r, arg, caption)
                x += widths[i]
            }
        }
        if (pattern.split && top.isNotEmpty()) {
            row(top, -24f)
            row(listOf(counters), 24f)
        } else row(top + counters, 0f)
        return SeatLayout(
            number,
            104f * s,
            angle,
            controls,
            (number - origin).rotate(-angle),
            (tools - base).rotate(-angle),
        )
    }

    private fun divider(i: Int): List<Target> {
        val v = board.ends[i] - board.center
        val u = v * (1f / v.length())
        val actions = buildList {
            if (game.players.size > Game.MIN_PLAYERS) add(Action.REMOVE)
            if (game.players.size < Game.MAX_PLAYERS) add(Action.ADD)
        }
        // Put the pair along its ray, clear of nearby totals, controls and the camera.
        val minD = 50f + actions.size * 22f
        val maxD = max(minD, v.length() - 38f - actions.size * 22f)
        fun controls(d: Float) = actions.mapIndexed { j, a ->
            Target(a, board.center + u * (d + (j - (actions.size - 1) / 2f) * 42f), 21f, ray = i)
        }
        val preferred = v.length() * .64f
        val obstacles = seats.flatMap {
            it.controls + Target(Action.NUMBER, it.number, it.size * .58f)
        }
        val distance =
            (0..20)
                .map { minD + (maxD - minD) * it / 20 }
                .maxBy { d ->
                    controls(d)
                        .minOf { t -> obstacles.minOf { (it.at - t.at).length() - it.radius } }
                        .coerceAtMost(46f) - abs(d - preferred) * .15f
                }
        return controls(distance)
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
        val p = game.players[index]
        val seat = seats[index]
        if (!game.playing) {
            dividers
                .minByOrNull { (point - it.at).length() }
                ?.let {
                    if ((point - it.at).length() < 24f) return it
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
                if ((d - v * (d.dot(v) / v.dot(v)).coerceIn(0f, 1f)).length() < 16f)
                    return Target(Action.DIVIDER, point, 16f, ray = i)
            }
            return Target(Action.NUMBER, point, 0f, p.id)
        }
        val local = (point - seat.number).rotate(-seat.rotation)
        return seat.controls.first { it.action == if (local.y < 0) Action.UP else Action.DOWN }
    }
}
