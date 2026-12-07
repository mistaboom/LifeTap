package dev.boomgar.lifetap.geometry

import kotlin.math.*

/** A rectangle with an optional rounded clearance around it. A point with clearance is a disk. */
internal data class Obstacle(
    val at: Pt,
    val w: Float = 0f,
    val h: Float = 0f,
    val clearance: Float = 0f,
) {
    fun blocks(point: Pt, halfWidth: Float, halfHeight: Float): Boolean {
        val dx = abs(point.x - at.x) - w - halfWidth
        val dy = abs(point.y - at.y) - h - halfHeight
        return (dx < 0 && dy < 0) || hypot(max(0f, dx), max(0f, dy)) < clearance
    }
}

/** Legal centers lie on the side where normal dot center >= limit. */
internal data class HalfPlane(val normal: Pt, val limit: Float)

/**
 * Fits axis-aligned controls in a convex polygon in the player's coordinate system. Each horizontal
 * scan leaves one legal interval between the polygon edges. The nearest free x is either the
 * preferred x, an edge, or the end of an obstacle's exclusion interval.
 */
internal class Placement(polygon: List<Pt>, extraEdges: List<HalfPlane> = emptyList()) {
    private val edges =
        polygon.indices.map { i ->
            val a = polygon[i]
            val d = polygon[(i + 1) % polygon.size] - a
            val n = Pt(-d.y, d.x) * (1f / d.length())
            HalfPlane(n, n.dot(a))
        } + extraEdges
    private val top = polygon.minOf { it.y }
    private val bottom = polygon.maxOf { it.y }

    fun fits(shape: Obstacle, obstacles: List<Obstacle>) =
        edges.all { (n, limit) ->
            n.dot(shape.at) >= limit + abs(n.x) * shape.w + abs(n.y) * shape.h + shape.clearance
        } &&
            obstacles.none {
                it.copy(clearance = it.clearance + shape.clearance)
                    .blocks(shape.at, shape.w, shape.h)
            }

    /** Bound the origin of a group by the most restrictive member at each polygon edge. */
    fun contain(group: List<Obstacle>): List<HalfPlane> = edges.map { (n, limit) ->
        HalfPlane(
            n,
            limit + group.maxOf { abs(n.x) * it.w + abs(n.y) * it.h + it.clearance - n.dot(it.at) },
        )
    }

    /** Move several shapes as one. Express each collision as a forbidden group origin. */
    fun nearestGroup(preferred: Pt, group: List<Obstacle>, obstacles: List<Obstacle>): Pt? {
        val blocked = group.flatMap { part ->
            obstacles.map { fixed ->
                Obstacle(
                    fixed.at - part.at,
                    fixed.w + part.w,
                    fixed.h + part.h,
                    fixed.clearance + part.clearance,
                )
            }
        }
        return search(preferred, 0f, 0f, blocked, contain(group))
    }

    /**
     * Try the seat centerline first. Intersect the ray with the inset polygon, then walk inward
     * from the rim for a counter or outward from the hub for a crown. A camera cutout can move the
     * counter along the line. If the score blocks the entire interval, slide to its side.
     */
    fun radial(
        hub: Pt,
        axis: Pt,
        rim: Pt,
        outer: Boolean,
        w: Float,
        h: Float,
        radius: Float,
        obstacles: List<Obstacle>,
        constraints: List<HalfPlane>,
    ): Pt? {
        val bounds =
            edges.map { (n, limit) ->
                HalfPlane(n, limit + abs(n.x) * w + abs(n.y) * h + radius)
            } + constraints
        val blocked = obstacles.map { it.copy(clearance = it.clearance + radius) }
        var near = if (outer) -axis.dot(hub) else 0f
        var far = if (outer) axis.dot(rim - hub) else -axis.dot(hub)
        for ((n, limit) in bounds) {
            val rate = n.dot(axis)
            val gap = limit - n.dot(hub)
            when {
                rate > 1e-5f -> near = max(near, gap / rate)
                rate < -1e-5f -> far = min(far, gap / rate)
                gap > 0 -> return search(if (outer) rim else hub, w, h, blocked, bounds)
            }
        }
        var d = if (outer) far else near
        while (d in near..far) {
            val at = hub + axis * d
            if (blocked.none { it.blocks(at, w, h) }) return at
            d += if (outer) -2f else 2f
        }
        return search(if (outer) rim else hub, w, h, blocked, bounds)
    }

    fun nearest(
        preferred: Pt,
        w: Float,
        h: Float,
        obstacles: List<Obstacle>,
        constraints: List<HalfPlane> = emptyList(),
    ): Pt? {
        val bounds =
            edges.map { (n, limit) ->
                HalfPlane(n, limit + abs(n.x) * w + abs(n.y) * h)
            } + constraints
        return search(preferred, w, h, obstacles, bounds)
    }

    private fun search(
        preferred: Pt,
        w: Float,
        h: Float,
        obstacles: List<Obstacle>,
        bounds: List<HalfPlane>,
    ): Pt? {
        var best: Pt? = null
        var cost = Float.POSITIVE_INFINITY
        val starts = FloatArray(obstacles.size)
        val ends = FloatArray(obstacles.size)
        fun scan(y: Float) {
            val dy = y - preferred.y
            if (dy * dy >= cost) return
            var left = Float.NEGATIVE_INFINITY
            var right = Float.POSITIVE_INFINITY
            for ((n, limit) in bounds) {
                val bound = limit - n.y * y
                when {
                    n.x > 1e-5f -> left = max(left, bound / n.x)
                    n.x < -1e-5f -> right = min(right, bound / n.x)
                    bound > 0 -> return
                }
                if (left > right) return
            }
            var count = 0
            for (o in obstacles) {
                val gap = abs(y - o.at.y) - h - o.h
                if (gap >= o.clearance) continue
                val reach = w + o.w + sqrt(max(0f, o.clearance * o.clearance - max(0f, gap).pow(2)))
                starts[count] = o.at.x - reach
                ends[count++] = o.at.x + reach
            }
            for (i in -1 until count * 2) {
                val x =
                    when {
                        i == -1 -> preferred.x.coerceIn(left, right)
                        i % 2 == 0 -> starts[i / 2]
                        else -> ends[i / 2]
                    }
                if (x < left || x > right) continue
                val dx = x - preferred.x
                val distance = dx * dx + dy * dy
                if (distance >= cost || (0 until count).any { x > starts[it] && x < ends[it] })
                    continue
                best = Pt(x, y)
                cost = distance
            }
        }
        // Anchor rows to the preferred point so small divider changes don't shift the grid.
        scan(preferred.y)
        val step = 5f
        for (i in 1..ceil(max(abs(top - preferred.y), abs(bottom - preferred.y)) / step).toInt()) {
            if (i * step >= sqrt(cost)) break
            scan(preferred.y - i * step)
            scan(preferred.y + i * step)
        }
        return best
    }
}
