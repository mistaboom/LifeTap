package dev.boomgar.lifetap.geometry

import kotlin.math.*

/** A clockwise convex wedge clipped to the screen. Its first vertex is the hub. */
class Sector internal constructor(val polygon: List<Pt>) {
    private val hub = polygon.first()
    private val edges =
        polygon.indices.map { i ->
            val a = polygon[i]
            val edge = polygon[(i + 1) % polygon.size] - a
            Plane(a, Pt(-edge.y, edge.x) * (1f / edge.length()))
        }

    private val area: Float
    val center: Pt

    init {
        var area = 0f
        var sum = Pt(0f, 0f)
        for (i in 1 until polygon.lastIndex) {
            val a = polygon[i] - hub
            val b = polygon[i + 1] - hub
            val weight = a.x * b.y - b.x * a.y
            sum += (a + b) * weight
            area += weight
        }
        this.area = area / 2f
        center = hub + sum * (1f / (3 * area))
    }

    /**
     * Centroid of the visible area after removing a circular sector around the hub. On a long
     * half-screen the centroid can still fall inside the disk. In that case move outward along the
     * same ray, at most halfway across the remaining strip. The disk must fit inside the board's
     * outer rectangle.
     */
    internal fun centerOutside(radius: Float, desiredGap: Float): Pt {
        if (radius <= 0f) return center
        val first = polygon[1] - hub
        val last = polygon.last() - hub
        val a = first * (1f / first.length())
        val b = last * (1f / last.length())
        val sweep = acos(a.dot(b).coerceIn(-1f, 1f))
        val remaining = area - sweep * radius * radius / 2f
        if (remaining <= 0f) return center
        // Integrating the x and y components over the removed arc gives its first moment.
        val removedMoment = Pt(b.y - a.y, a.x - b.x) * (radius * radius * radius / 3f)
        val offset = ((center - hub) * area - removedMoment) * (1f / remaining)
        val distance = offset.length()
        if (distance >= radius + desiredGap || distance < .001f) return hub + offset
        val ray = offset * (1f / distance)
        val rim = edges.minOf { (origin, normal) ->
            val projection = ray.dot(normal)
            if (projection < -1e-5f) (origin - hub).dot(normal) / projection
            else Float.POSITIVE_INFINITY
        }
        val gap = min(desiredGap, (rim - radius) / 2f)
        return hub + ray * max(distance, radius + gap)
    }

    internal fun holdsCircle(radius: Float) = inset(radius).isNotEmpty()

    private data class Plane(val origin: Pt, val normal: Pt)

    /** Clip the polygon against each inward-shifted edge. */
    internal fun inset(offset: Float): List<Pt> {
        if (offset == 0f) return polygon
        var points = polygon
        for ((origin, normal) in edges) {
            if (points.isEmpty()) break
            val next = ArrayList<Pt>(points.size + 1)
            var a = points.last()
            var da = (a - origin).dot(normal) - offset
            for (b in points) {
                val db = (b - origin).dot(normal) - offset
                if ((da >= 0) != (db >= 0)) next.add(a + (b - a) * (da / (da - db)))
                if (db >= 0) next.add(b)
                a = b
                da = db
            }
            points = next
        }
        return points
    }
}
