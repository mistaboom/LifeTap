package dev.boomgar.lifetap

import dev.boomgar.lifetap.TableMetrics as M
import dev.boomgar.lifetap.geometry.*
import dev.boomgar.lifetap.model.*
import kotlin.math.*

/** Cut across the screen corners before fitting controls against the outer rim. */
internal fun Board.cornerLimits(transform: (Pt) -> Pt): List<HalfPlane> =
    listOf(Pt(0f, 0f), Pt(width, 0f), Pt(width, height), Pt(0f, height)).map { corner ->
        val offset = Pt(sign(center.x - corner.x), sign(center.y - corner.y)) * (M.cornerInset / 2)
        val edge = transform(corner + offset)
        val normal = edge - transform(corner)
        val unit = normal * (1f / normal.length())
        HalfPlane(unit, unit.dot(edge))
    }

/** Work in the player's axes, centered on the portion of the slice visible around the menu. */
internal class SeatPlacement(
    board: Board,
    index: Int,
    private val player: Player,
    dividers: List<Target>,
    menuRadius: Float = 0f,
    private val closed: SeatLayout? = null,
) {
    private val sector = board.sectors[index]
    private val angle = player.rotation.toFloat()
    private val origin = Pt(0f, 0f)
    private val center = sector.centerOutside(menuRadius, M.scoreHalfWidth)

    private fun local(p: Pt) = (p - center).rotate(-angle)

    private fun screen(p: Pt) = center + p.rotate(angle)

    private val room = Placement(sector.polygon.map(::local), board.cornerLimits(::local))
    private val hub = local(board.center)
    // A ray through the slice centroid reaches its far corner on a rectangular quarter
    // and bisects a half-screen. Keep the same ray as the opening menu moves the score.
    private val outward = sector.center - board.center
    private val axis = outward.rotate(-angle) * (1f / outward.length())
    private val rim =
        local(
            board.center +
                outward * min(board.center.x / abs(outward.x), board.center.y / abs(outward.y))
        )
    private val hubClearance = max(M.hubClearance, menuRadius)
    private val fixed =
        listOf(
            Obstacle(hub, clearance = hubClearance),
            Obstacle(local(Pt(board.center.x, M.cameraY)), clearance = M.cameraClearance),
        ) + dividers.map { Obstacle(local(it.at), clearance = M.dividerHitRadius) }

    /** Pill centers span a horizontal or vertical segment with a circular cap at each end. */
    private data class Group(val buttons: List<Target>, val w: Float = 0f, val h: Float = 0f)

    private data class Arrangement(
        val scale: Float,
        val unit: Float,
        val tools: List<Target>,
        val rotate: Pt,
        val cost: Float,
    )

    fun layout(playing: Boolean): SeatLayout {
        val crowns = crownGroups(playing)
        val badge =
            player.visibleCounter
                ?.let { CounterCatalog.resolve(it).badge(player.counters.getValue(it)) }
                .orEmpty()
        val counter =
            Group(
                listOf(tool(Action.COUNTERS, caption = badge)),
                w = if (badge.isEmpty()) 0f else (M.counterWidth - M.controlStep) / 2,
            )
        val fit =
            (if (closed != null) arrange(crowns, counter, playing, true) else null)
                ?: arrange(crowns, counter, playing, false)
                // Keep a stable target list even during an initial one-pixel measurement.
                ?: Arrangement(.2f, .4f, crowns.first().buttons + counter.buttons, Pt(60f, 0f), 0f)
        val controls = buildList {
            fun button(action: Action, at: Pt) {
                add(
                    Target(action, screen(at), M.controlRadius * fit.unit, player.id, angle = angle)
                )
            }
            if (!playing) button(Action.ROTATE, fit.rotate)
            val offset = M.signOffset * fit.scale
            button(if (playing) Action.UP else Action.PRESET_UP, Pt(0f, -offset))
            button(if (playing) Action.DOWN else Action.PRESET_DOWN, Pt(0f, offset))
            for (t in fit.tools) add(t.copy(at = screen(t.at), radius = t.radius * fit.unit))
        }
        return SeatLayout(center, M.scoreSize * fit.scale, angle, controls)
    }

    // Preserve separation along a fixed axis while each tool and the number move linearly.
    private fun paths(group: Group, scale: Float, unit: Float): List<HalfPlane> = buildList {
        val start = requireNotNull(closed)
        val r = M.controlRadius * unit
        for (tool in group.buttons) {
            val from =
                local(
                    start.controls
                        .first { it.action == tool.action && it.commander == tool.commander }
                        .at
                )
            val offset = tool.at * unit
            fun avoid(old: Pt, end: Pt, radius: Float) {
                val delta = from - old
                val n = delta * (1f / delta.length())
                add(HalfPlane(n, n.dot(end - offset) + r + radius))
            }
            avoid(hub, hub, hubClearance)
            avoid(local(start.number), origin, M.scoreHalfWidth * scale)
            for (sign in start.controls) {
                val y =
                    when (sign.action) {
                        Action.UP -> -M.signOffset
                        Action.DOWN -> M.signOffset
                        else -> continue
                    }
                avoid(local(sign.at), Pt(0f, y * scale), r)
            }
        }
    }

    private fun arrange(
        crowns: List<Group>,
        counter: Group,
        playing: Boolean,
        preservePaths: Boolean,
    ): Arrangement? {
        var best: Arrangement? = null
        var largestFit = 0f
        for (step in 36 downTo 1) {
            val scale = max(.2f, step / 20f)
            if (scale < largestFit * .65f) break
            val unit = min(1f, step / 20f + .24f)
            val margin = M.edgeMargin * unit / 2
            val radius = M.minimumHitRadius * unit + margin
            val w = M.scoreHalfWidth * scale
            val h = M.signOffset * scale + M.controlRadius * unit
            val score = Obstacle(origin, h = h - w, clearance = w + margin)
            if (!room.fits(score, fixed)) continue
            val obstacles = fixed + score
            fun place(group: Group, outer: Boolean, occupied: List<Obstacle>): Pt? =
                room.radial(
                    hub,
                    axis,
                    rim,
                    outer,
                    group.w * unit,
                    group.h * unit,
                    radius,
                    occupied,
                    if (preservePaths) paths(group, scale, unit) else emptyList(),
                )
            val far = place(counter, true, obstacles) ?: continue
            val occupied = obstacles + Obstacle(far, counter.w * unit, counter.h * unit, radius)
            for (group in crowns) {
                val near =
                    if (group.buttons.isEmpty()) hub else place(group, false, occupied) ?: continue
                val rotate =
                    if (playing) origin
                    else {
                        val taken =
                            if (group.buttons.isEmpty()) occupied
                            else occupied + Obstacle(near, group.w * unit, group.h * unit, radius)
                        listOf(1f, -1f)
                            .mapNotNull { side ->
                                val preferred = Pt(side * (w + radius + margin), 0f)
                                room.nearest(preferred, radius, radius, taken)?.let {
                                    it to (it - preferred).length()
                                }
                            }
                            .minByOrNull { it.second }
                            ?.first ?: continue
                    }
                if (largestFit == 0f) largestFit = scale
                // Allow a small reduction in type size when it brings a tool back onto the ray.
                val cost =
                    (near - hub).length() +
                        (far - rim).length() +
                        1.7f * lateral(near) +
                        lateral(far) - scale * M.scoreSize * 3f
                if (best == null || cost < best.cost) {
                    val buttons =
                        group.buttons.map { it.copy(at = near + it.at * unit) } +
                            counter.buttons.single().copy(at = far)
                    best = Arrangement(scale, unit, buttons, rotate, cost)
                }
            }
            if (best != null && best.tools.all { lateral(it.at) <= M.controlStep }) break
        }
        return best
    }

    private fun lateral(p: Pt): Float {
        val d = p - hub
        return abs(d.x * axis.y - d.y * axis.x)
    }

    private fun tool(action: Action, commander: Int = -1, caption: String = "") =
        Target(action, origin, M.controlRadius, player.id, commander, angle, caption)

    private fun crownGroups(playing: Boolean): List<Group> {
        val crowns = player.commanders
        val row = buildList {
            if (!playing) {
                if (crowns.isNotEmpty()) add(tool(Action.LESS))
                add(
                    tool(
                        Action.COMMANDERS,
                        caption = if (crowns.size > 1) crowns.size.toString() else "",
                    )
                )
                add(tool(Action.MORE))
            } else {
                crowns.take(2).forEachIndexed { i, c ->
                    add(tool(Action.CROWN, c.id, if (crowns.size > 1) (i + 1).toString() else ""))
                }
                if (crowns.size > 2) add(tool(Action.COMMANDERS, caption = "+"))
            }
        }
        if (row.size <= 1) return listOf(Group(row))
        val span = (row.size - 1) * M.controlStep / 2
        return listOf(
            Group(
                row.mapIndexed { i, t -> t.copy(at = Pt(i * M.controlStep - span, 0f)) },
                w = span,
            ),
            Group(
                row.mapIndexed { i, t -> t.copy(at = Pt(0f, span - i * M.controlStep)) },
                h = span,
            ),
        )
    }
}

/**
 * When the ring leaves only a narrow strip beside the score, slide the existing controls together
 * into a wider part of the slice. Keeping their relative positions prevents them crossing while the
 * ring opens.
 */
internal class RingPlacement(
    private val board: Board,
    index: Int,
    private val start: SeatLayout,
    private val inner: Float,
    private val outer: Float,
) {
    private val room = Placement(board.sectors[index].polygon, board.cornerLimits { it })
    private val parts =
        start.controls.map {
            Obstacle(
                it.at,
                clearance =
                    it.radius *
                        if (it.action == Action.COUNTERS && it.caption.isNotEmpty()) 1.7f else 1f,
            )
        } + Obstacle(start.number, clearance = start.size * M.scoreHalfWidth / M.scoreSize)

    fun fit(centered: SeatLayout, minimumSize: Float = 60f): SeatLayout {
        val safe = clears(centered)
        if (safe && centered.size >= minimumSize) return centered
        var best: SeatLayout? = if (safe) centered else null
        fun quality(end: SeatLayout) = end.size - (end.number - centered.number).length() * .07f
        for (step in (if (start.size < 42f) 14 else 10) downTo 5) {
            val scale = step / 10f
            if (best != null && start.size * scale <= quality(best)) break
            val offsets = parts.map {
                Obstacle((it.at - start.number) * scale, clearance = it.clearance * scale + 1.5f)
            }
            val obstacles = buildList {
                for ((i, offset) in offsets.withIndex()) {
                    add(
                        Obstacle(
                            Pt(board.center.x, M.cameraY) - offset.at,
                            clearance = M.cameraClearance + offset.clearance,
                        )
                    )
                    // At fraction t each part is (1-t)*start + t*(anchor+offset).
                    // Solve for the forbidden disk in anchor coordinates.
                    for (frame in 1..8) {
                        val t = frame / 8f
                        val from = parts[i]
                        val at = (board.center - from.at * (1f - t)) * (1f / t) - offset.at
                        val radius =
                            ringRadius(inner, outer, t) +
                                from.clearance * (1f - t) +
                                offset.clearance * t
                        add(Obstacle(at, clearance = radius / t))
                    }
                }
            }
            val anchor =
                room.nearest(centered.number, 0f, 0f, obstacles, room.contain(offsets)) ?: continue
            val moved =
                start.copy(
                    number = anchor,
                    size = start.size * scale,
                    controls =
                        start.controls.mapIndexed { i, button ->
                            button.copy(at = anchor + offsets[i].at, radius = button.radius * scale)
                        },
                )
            if (best == null || quality(moved) > quality(best)) best = moved
        }
        return best ?: centered
    }

    private fun clears(end: SeatLayout): Boolean {
        for (frame in 1..10) {
            val t = frame / 10f
            val number = start.number + (end.number - start.number) * t
            val digits = (start.size * (1f - t) + end.size * t) * M.scoreHalfWidth / M.scoreSize
            if ((number - board.center).length() < ringRadius(inner, outer, t) + digits)
                return false
            val positions =
                start.controls.mapIndexed { i, a ->
                    val b = end.controls[i]
                    a.at + (b.at - a.at) * t
                }
            for ((i, at) in positions.withIndex()) {
                val radius = start.controls[i].radius * (1f - t) + end.controls[i].radius * t
                if ((at - board.center).length() < ringRadius(inner, outer, t) + radius)
                    return false
                when (start.controls[i].action) {
                    Action.UP,
                    Action.DOWN,
                    Action.PRESET_UP,
                    Action.PRESET_DOWN -> Unit
                    else -> if ((at - number).length() < digits + radius) return false
                }
                for (j in 0 until i) {
                    // Totals are readouts. They can sit closer together than touch buttons.
                    val other = start.controls[j]
                    val spacing =
                        if (
                            start.controls[i].action == Action.DAMAGE_TOTAL ||
                                other.action == Action.DAMAGE_TOTAL
                        ) {
                            radius + other.radius * (1f - t) + end.controls[j].radius * t
                        } else max(M.minimumHitRadius, radius * 1.7f)
                    if ((at - positions[j]).length() < spacing) return false
                }
            }
        }
        return true
    }
}

// Let the controls start moving before the disk fills the space they leave.
internal fun ringRadius(inner: Float, outer: Float, progress: Float) =
    inner + (outer - inner) * progress * progress
