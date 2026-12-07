package dev.boomgar.lifetap

import dev.boomgar.lifetap.TableMetrics as M
import dev.boomgar.lifetap.geometry.*
import kotlin.math.*

private fun Target.isFlag() = action == Action.COUNTER_VALUE || action == Action.DAMAGE_TOTAL

/** The seat owns the stack button. Only its flags may move as more values are added. */
internal fun SeatLayout.withDamageRow(
    board: Board,
    index: Int,
    hubRadius: Float,
    commanderIds: List<Int>,
    previous: SeatLayout? = null,
    counterKeys: List<String> = emptyList(),
    dividers: List<Target> = emptyList(),
): SeatLayout {
    if (commanderIds.isEmpty() && counterKeys.isEmpty()) return this
    val counter = controls.first { it.action == Action.COUNTERS }
    val flags =
        counterKeys.map { counter.copy(action = Action.COUNTER_VALUE, key = it) } +
            commanderIds.map { counter.copy(action = Action.DAMAGE_TOTAL, commander = it) }
    val base = controls.filterNot { it.isFlag() }
    fun local(at: Pt) = (at - counter.at).rotate(-rotation)
    fun screen(at: Pt) = counter.at + at.rotate(rotation)
    val room = Placement(board.sectors[index].polygon.map(::local), board.cornerLimits(::local))
    fun obstacles(seat: SeatLayout) = buildList {
        add(Obstacle(local(board.center), clearance = hubRadius))
        add(Obstacle(local(Pt(board.center.x, M.cameraY)), clearance = M.cameraClearance))
        val pill =
            seat.takeIf { it.controls.any { c -> c.action == Action.PRESET_UP } }?.scorePill()
        if (pill == null)
            add(
                Obstacle(local(seat.number), clearance = M.scoreHalfWidth * seat.size / M.scoreSize)
            )
        else
            add(
                Obstacle(
                    local(pill.center),
                    h = max(0f, pill.height - pill.width),
                    clearance = pill.width,
                )
            )
        seat.controls
            .filterNot { it.isFlag() }
            .forEach { add(Obstacle(local(it.at), clearance = it.radius)) }
        dividers.forEach { add(Obstacle(local(it.at), clearance = M.dividerHitRadius)) }
    }
    val fixed = obstacles(this)
    if (previous != null) {
        val old = previous.controls.filter { it.isFlag() }
        if (
            old.size == flags.size &&
                flags.indices.all {
                    old[it].commander == flags[it].commander && old[it].key == flags[it].key
                }
        ) {
            val row = room.moveRow(old, counter.at, rotation, obstacles(previous), fixed)
            if (row != null) return copy(controls = base + row)
        }
    }
    val origin = Pt(0f, 0f)
    // Prefer a tidy row on either side of the stack. Wrap above or below existing
    // flags, then use free space along a sloping divider. All candidates leave a
    // gap around the painted capsule, including its rounded ends.
    fun fit(radius: Float): List<Target>? {
        val gap = M.flagSpacing * radius / M.flagRadius
        val extension = radius * M.flagExtension
        val clearance = radius + gap
        val occupied = fixed.toMutableList()
        val neighbors = mutableListOf(Obstacle(origin, clearance = counter.radius))
        return flags.map { flag ->
            var best: Pt? = null
            var cost = Float.POSITIVE_INFINITY
            fun consider(at: Pt, penalty: Float) {
                val distance = at.length() + penalty
                if (
                    distance >= cost ||
                        !room.fits(Obstacle(at, extension, clearance = clearance), occupied)
                )
                    return
                best = at
                cost = distance
            }
            for (neighbor in neighbors) {
                val dy = neighbor.clearance + clearance + .01f
                val dx = neighbor.w + extension + dy
                for (side in listOf(1f, -1f)) {
                    consider(neighbor.at + Pt(side * dx, 0f), 0f)
                    consider(neighbor.at + Pt(0f, side * dy), M.controlStep * .75f)
                }
            }
            val fallback =
                room.nearestGroup(
                    origin,
                    listOf(Obstacle(origin, extension, clearance = clearance)),
                    occupied,
                )
            if (fallback != null && fallback.length() + M.controlStep < cost) best = fallback
            val at = best ?: return null
            val part = Obstacle(at, w = extension, clearance = radius)
            occupied.add(part)
            neighbors.add(part)
            flag.copy(at = screen(at), radius = radius)
        }
    }
    var best: List<Target>? = null
    var cost = Float.POSITIVE_INFINITY
    var scale = 1f
    while (scale >= .02f) {
        val radius = M.flagRadius * scale
        val penalty = (M.flagRadius - radius) * 20f
        if (penalty >= cost) break
        val row = fit(radius)
        if (row != null) {
            val distance = row.maxOf { local(it.at).length() }
            if (distance + penalty < cost) {
                cost = distance + penalty
                best = row
            }
        }
        scale *= .85f
    }
    // Preserve target identities during an initial one-pixel measurement.
    return copy(controls = base + (best ?: flags.map { it.copy(radius = 0f) }))
}

/**
 * Keep the same arrangement as the menu opens. Separating the two endpoints along the same axis
 * keeps every intermediate position clear during linear interpolation.
 */
private fun Placement.moveRow(
    old: List<Target>,
    desired: Pt,
    angle: Float,
    before: List<Obstacle>,
    after: List<Obstacle>,
): List<Target>? {
    val start = old.map { (it.at - desired).rotate(-angle) }
    val offsets = start.map { it - start.first() }
    // Favor leaving a fitted row where it already sits when both positions are legal.
    val preferred = start.first() * .5f
    for (step in 10 downTo 3) {
        val scale = step / 10f
        val parts = old.mapIndexed { i, button ->
            Obstacle(
                offsets[i] * scale,
                w = button.extension * scale,
                clearance = (button.radius + 1f) * scale,
            )
        }
        val bounds = contain(parts).toMutableList()
        for ((i, part) in parts.withIndex()) {
            for ((j, end) in after.withIndex()) {
                val delta = start[i] - before[j].at
                if (delta.length() < .001f) continue
                val n = delta * (1f / delta.length())
                val gap =
                    end.clearance + part.clearance + abs(n.x) * (part.w + end.w) + abs(n.y) * end.h
                bounds.add(HalfPlane(n, n.dot(end.at - part.at) + gap))
            }
        }
        val at = nearest(preferred, 0f, 0f, emptyList(), bounds) ?: continue
        return old.mapIndexed { i, button ->
            button.copy(
                at = desired + (at + parts[i].at).rotate(angle),
                radius = button.radius * scale,
            )
        }
    }
    return null
}
