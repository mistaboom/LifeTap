package dev.boomgar.lifetap.geometry

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/** Width and height are measured along the requested local axes. */
data class Box(val center: Pt, val width: Float, val height: Float)

/** A clockwise convex wedge clipped to the screen. Its first vertex is the hub. */
class Sector internal constructor(val polygon: List<Pt>) {
    private val hub = polygon.first()
    private val edges =
        polygon.indices.map { i ->
            val a = polygon[i]
            val edge = polygon[(i + 1) % polygon.size] - a
            Plane(a, Pt(-edge.y, edge.x) * (1f / edge.length()))
        }

    val center: Pt = run {
        var area = 0f
        var sum = Pt(0f, 0f)
        for (i in 1 until polygon.lastIndex) {
            val a = polygon[i] - hub
            val b = polygon[i + 1] - hub
            val weight = a.x * b.y - b.x * a.y
            sum += (a + b) * weight
            area += weight
        }
        hub + sum * (1f / (3 * area))
    }

    internal fun holdsCircle(radius: Float) = inset { radius }.isNotEmpty()

    /**
     * Largest rectangle at this aspect and rotation that clears the edges and hub. Margin applies
     * to both. Prefer positions close to the centroid on long seats. A zero-sized box means the
     * requested clearances leave no usable space.
     */
    fun fit(
        rotation: Float,
        aspect: Float = 1f,
        margin: Float = 0f,
        hubRadius: Float = 0f,
        topInset: Float = 0f,
    ): Box {
        require(aspect > 0f && aspect.isFinite() && margin >= 0 && hubRadius >= 0)
        val u = direction(rotation)
        val v = Pt(-u.y, u.x)
        val clearance = hubRadius + margin
        // For a trial half-height, shift each edge by the rectangle's projection.
        // The polygon that remains is the set of possible rectangle centers.
        fun offset(n: Pt, h: Float) =
            margin +
                h * (aspect * abs(u.dot(n)) + abs(v.dot(n))) +
                (if (n.y > .99999f) topInset else 0f)
        fun positions(h: Float) = inset { n -> offset(n, h) }
        fun clear(p: Pt, h: Float): Boolean {
            val d = p - hub
            return hypot(max(0f, abs(d.dot(u)) - h * aspect), max(0f, abs(d.dot(v)) - h)) >=
                clearance
        }

        var low = 0f
        var high = polygon.maxOf { (it - hub).length() }
        repeat(19) {
            val h = (low + high) / 2
            // Distance to the rectangle is convex, so a feasible center exists
            // iff at least one vertex of the center polygon clears the hub.
            if (positions(h).any { clear(it, h) }) low = h else high = h
        }
        if (low == 0f) return Box(center, 0f, 0f)
        val possible = positions(low)
        // Include projections onto the edges. Otherwise a centered seat whose
        // content just touches the hub can drift to one of two equivalent corners.
        val projections =
            possible.indices.map { i ->
                val a = possible[i]
                val d = possible[(i + 1) % possible.size] - a
                if (d.dot(d) == 0f) a else a + d * ((center - a).dot(d) / d.dot(d)).coerceIn(0f, 1f)
            }
        val nearest =
            if (
                edges.all { (a, n) ->
                    (center - a).dot(n) >= offset(n, low)
                }
            )
                center
            else projections.minBy { (it - center).length() }

        val anchor =
            if (clear(nearest, low)) nearest
            else {
                // Slide only as far from the preferred position as the hub requires.
                (possible + projections)
                    .filter { clear(it, low) }
                    .map { vertex ->
                        var near = nearest
                        var far = vertex
                        repeat(16) {
                            val mid = (near + far) * .5f
                            if (clear(mid, low)) far = mid else near = mid
                        }
                        far
                    }
                    .minBy { (it - center).length() }
            }
        return Box(anchor, low * 2 * aspect, low * 2)
    }

    private data class Plane(val origin: Pt, val normal: Pt)

    /** Clip the polygon against each inward-shifted edge. */
    private fun inset(distance: (Pt) -> Float): List<Pt> {
        var points = polygon
        for ((origin, normal) in edges) {
            if (points.isEmpty()) break
            val offset = distance(normal)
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
