package dev.boomgar.lifetap.geometry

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

    internal fun holdsCircle(radius: Float) = inset(radius).isNotEmpty()

    private data class Plane(val origin: Pt, val normal: Pt)

    /** Clip the polygon against each inward-shifted edge. */
    private fun inset(offset: Float): List<Pt> {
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
