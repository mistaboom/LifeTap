package dev.boomgar.lifetap

import dev.boomgar.lifetap.TableMetrics as M
import dev.boomgar.lifetap.geometry.*
import kotlin.math.*

/**
 * Keep the counter at its usual outer position whenever possible. Try a row on either side,
 * wrapping it before sacrificing legibility or moving the counter far from its corner. All fitting
 * happens in the recipient's axes, with the original counter as the origin.
 */
internal fun SeatLayout.withDamageRow(
    board: Board,
    index: Int,
    hubRadius: Float,
    commanderIds: List<Int>,
    previous: SeatLayout? = null,
): SeatLayout {
    if (commanderIds.isEmpty()) return this
    val counter = controls.first { it.action == Action.COUNTERS }
    fun local(at: Pt) = (at - counter.at).rotate(-rotation)
    fun screen(at: Pt) = counter.at + at.rotate(rotation)
    val room = Placement(board.sectors[index].polygon.map(::local), board.cornerLimits(::local))
    fun obstacles(seat: SeatLayout) = buildList {
        add(Obstacle(local(board.center), clearance = hubRadius))
        add(Obstacle(local(Pt(board.center.x, M.cameraY)), clearance = M.cameraClearance))
        add(Obstacle(local(seat.number), clearance = M.scoreHalfWidth * seat.size / M.scoreSize))
        seat.controls
            .filter { it.action != Action.COUNTERS && it.action != Action.DAMAGE_TOTAL }
            .forEach { add(Obstacle(local(it.at), clearance = it.radius)) }
    }
    val fixed = obstacles(this)
    if (previous != null) {
        val old =
            previous.controls.filter {
                it.action == Action.COUNTERS || it.action == Action.DAMAGE_TOTAL
            }
        if (old.drop(1).map { it.commander } == commanderIds) {
            val row = room.moveRow(old, counter.at, rotation, obstacles(previous), fixed)
            if (row != null)
                return copy(
                    controls = controls.map { if (it == counter) row.first() else it } + row.drop(1)
                )
        }
    }
    val count = commanderIds.size
    val origin = Pt(0f, 0f)
    var best: SeatLayout? = null
    var bestCost = Float.POSITIVE_INFINITY

    // A pinned counter is a capsule. The damage block is a rounded rectangle joining
    // its four outermost circles, so the number of placement constraints stays constant.
    fun trySize(counterRadius: Float, radius: Float) {
        val scale = radius / M.damageRadius
        val spacing = M.damageSpacing * scale
        val step = 2f * radius + spacing
        val extension = if (counter.caption.isEmpty()) 0f else counterRadius * .7f
        val button = Obstacle(origin, w = extension, clearance = counterRadius + spacing)
        val first = extension + counterRadius + radius + spacing
        val costOfSize = (M.damageRadius - radius) * 12f
        for (rows in 1..count) {
            val penalty = costOfSize + (rows - 1) * M.controlStep * .8f
            if (penalty >= bestCost) break
            val columns = (count + rows - 1) / rows
            if ((count + columns - 1) / columns != rows) continue
            for (vertical in if (rows == 1) listOf(1f) else listOf(1f, -1f)) {
                // Put the counter at either end first. Splitting a long row around
                // it can keep all the totals at full size near the camera cutout.
                fun fit(left: Int) {
                    val split = left in 1 until columns
                    val baseCost = penalty + if (split) M.damageSpacing else 0f
                    if (baseCost >= bestCost) return
                    val group = buildList {
                        add(button)
                        fun block(side: Float, span: Int) {
                            if (span == 0) return
                            val w = (span - 1) * step / 2f
                            val h = (rows - 1) * step / 2f
                            add(
                                Obstacle(
                                    Pt(side * (first + w), vertical * h),
                                    w,
                                    h,
                                    radius + spacing,
                                )
                            )
                        }
                        block(-1f, left)
                        block(1f, columns - left)
                    }
                    val at = room.nearestGroup(origin, group, fixed) ?: return
                    val cost = baseCost + at.length()
                    if (cost >= bestCost) return
                    bestCost = cost
                    val totals = commanderIds.mapIndexed { i, commander ->
                        val column = i % columns - left
                        val x =
                            if (column < 0) -first + (column + 1) * step else first + column * step
                        val offset = Pt(x, vertical * (i / columns) * step)
                        Target(
                            Action.DAMAGE_TOTAL,
                            screen(at + offset),
                            radius,
                            counter.id,
                            commander,
                            rotation,
                        )
                    }
                    best =
                        copy(
                            controls =
                                controls.map {
                                    if (it == counter)
                                        counter.copy(at = screen(at), radius = counterRadius)
                                    else it
                                } + totals
                        )
                }
                fit(0)
                fit(columns)
                if (columns >= 2) {
                    fit(columns / 2)
                    if (columns % 2 != 0) fit(columns / 2 + 1)
                }
            }
        }
    }

    for (scale in listOf(1f, .85f, .7f, .55f)) trySize(counter.radius, M.damageRadius * scale)
    // An unusually narrow wedge with an expanded menu may need a smaller counter too.
    var scale = .5f
    while (best == null && scale >= .02f) {
        trySize(counter.radius * scale, M.damageRadius * scale)
        scale *= .7f
    }
    // A view can be measured at one pixel before its first real layout. Preserve target
    // identities so interpolation always has a matching endpoint, even on that first frame.
    return best
        ?: copy(
            controls =
                controls +
                    commanderIds.map { id ->
                        Target(Action.DAMAGE_TOTAL, counter.at, 0f, counter.id, id, rotation)
                    }
        )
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
            val extra =
                if (button.action == Action.COUNTERS && button.caption.isNotEmpty())
                    button.radius * .7f
                else 0f
            Obstacle(
                offsets[i] * scale,
                w = extra * scale,
                clearance = (button.radius + 1f) * scale,
            )
        }
        val bounds = contain(parts).toMutableList()
        for ((i, part) in parts.withIndex()) {
            for ((j, end) in after.withIndex()) {
                val delta = start[i] - before[j].at
                if (delta.length() < .001f) continue
                val n = delta * (1f / delta.length())
                val gap = end.clearance + part.clearance + abs(n.x) * part.w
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
