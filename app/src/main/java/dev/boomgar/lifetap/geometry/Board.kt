package dev.boomgar.lifetap.geometry

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** Screen coordinates. Angles increase clockwise in degrees, starting at the right. */
data class Pt(val x: Float, val y: Float) {
    operator fun plus(other: Pt) = Pt(x + other.x, y + other.y)

    operator fun minus(other: Pt) = Pt(x - other.x, y - other.y)

    operator fun times(scale: Float) = Pt(x * scale, y * scale)

    internal fun dot(other: Pt) = x * other.x + y * other.y

    internal fun length() = hypot(x, y)

    internal fun angle() = wrap(Math.toDegrees(atan2(y, x).toDouble()).toFloat())
}

internal fun direction(degrees: Float): Pt {
    val radians = Math.toRadians(degrees.toDouble())
    return Pt(cos(radians).toFloat(), sin(radians).toFloat())
}

private fun wrap(value: Float) = ((value % 360f) + 360f) % 360f

private fun signed(value: Float) = wrap(value + 180f) - 180f

/**
 * Ray i starts seat i, which extends clockwise to ray i + 1. Rays may straddle zero. Persist angles
 * instead of pixels so resizing the board preserves a layout.
 */
class Board(val width: Float, val height: Float, val angles: List<Float>) {
    /** Resolve automatic dividers at measurement time. A saved custom layout keeps its angles. */
    constructor(
        width: Float,
        height: Float,
        count: Int,
        angles: List<Float> = emptyList(),
    ) : this(width, height, angles.ifEmpty { defaults(count, width, height) }) {
        require(this.angles.size == count)
    }

    init {
        require(width > 0 && height > 0)
        require(angles.size in 2..6 && angles.all { it.isFinite() })
    }

    val center = Pt(width / 2, height / 2)
    private val corners = listOf(Pt(0f, 0f), Pt(width, 0f), Pt(width, height), Pt(0f, height))
    private val cornerAngles = corners.map { (it - center).angle() }

    private fun next(index: Int) = (index + 1) % angles.size

    private fun previous(index: Int) = (index + angles.lastIndex) % angles.size

    private fun end(angle: Float): Pt {
        val ray = direction(angle)
        val distance = min(center.x / abs(ray.x), center.y / abs(ray.y))
        val p = center + ray * distance
        // A corner detent must produce one vertex, even after a float round trip.
        return corners.firstOrNull { (it - p).length() < 0.001f }
            ?: Pt(p.x.coerceIn(0f, width), p.y.coerceIn(0f, height))
    }

    val ends = angles.map(::end)

    private fun sector(start: Float, finish: Float): Sector {
        val sweep = wrap(finish - start)
        val inside =
            corners.indices
                .filter { wrap(cornerAngles[it] - start) < sweep }
                .sortedBy { wrap(cornerAngles[it] - start) }
        return Sector(
            (listOf(center, end(start)) + inside.map { corners[it] } + end(finish)).distinct()
        )
    }

    val sectors = angles.indices.map { sector(angles[it], angles[next(it)]) }

    /** Every point belongs to one angular interval, including points on a divider. */
    fun hit(p: Pt): Int {
        val angle = (p - center).angle()
        return angles.indices.minBy { wrap(angle - angles[it]) }
    }

    // Retain exact defaults and corners even when they lie near a regular stop.
    private val stops by lazy {
        val special = defaults(angles.size, width, height) + cornerAngles
        special +
            (0 until 360 step 15).map(Int::toFloat).filter { a ->
                a % 90f == 0f || special.none { abs(signed(a - it)) < 5f }
            }
    }

    /** Return the closest legal stop, never letting a divider cross a neighbor. */
    fun drag(ray: Int, p: Pt, active: Float? = null): List<Float> {
        if (p == center) return angles
        val target = (p - center).angle()
        val old = angles[ray]
        // Keep the active detent through a small band around the midpoint. A finger
        // resting on the boundary between two stops shouldn't toggle the layout.
        fun bias(stop: Float) = if (stop == active) 2f else 0f
        if (angles.size == 2) {
            val snap = stops.minBy { abs(signed(it - target)) - bias(it) }
            return angles.indices.map { if (it == ray) snap else wrap(snap + 180f) }
        }
        val before = angles[previous(ray)]
        val after = angles[next(ray)]
        val left = wrap(old - before)
        val right = wrap(after - old)
        val delta = signed(target - old)
        val radius = min(width, height) * 0.16f
        val snap =
            (stops + old)
                .sortedBy { abs(signed(it - old) - delta) - bias(it) }
                .firstOrNull { a ->
                    val shift = signed(a - old)
                    // Keep both wedges convex and wide enough to contain a usable control.
                    left + shift in 1f..180.001f &&
                        right - shift in 1f..180.001f &&
                        sector(before, a).holdsCircle(radius) &&
                        sector(a, after).holdsCircle(radius)
                } ?: return angles
        return angles.toMutableList().apply { this[ray] = snap }
    }

    companion object {
        fun defaults(count: Int, width: Float, height: Float): List<Float> {
            // Aim through normalized points on the rim. The three-player Y and
            // six-player fan divide the screen area evenly on a tall phone.
            fun toward(x: Float, y: Float) = Pt(width * x, height * y).angle()
            return when (count) {
                2 -> listOf(180f, 0f)
                3 -> listOf(toward(-.5f, -1f / 3), toward(.5f, -1f / 3), 90f)
                4 -> listOf(180f, 270f, 0f, 90f)
                5 ->
                    listOf(
                        toward(-.4f, -.5f),
                        toward(.4f, -.5f),
                        toward(.5f, .2f),
                        90f,
                        toward(-.5f, .2f),
                    )
                6 ->
                    listOf(
                        toward(-1f / 3, -.5f),
                        toward(1f / 3, -.5f),
                        0f,
                        toward(1f / 3, .5f),
                        toward(-1f / 3, .5f),
                        180f,
                    )
                else -> error("Supported table sizes are 2 through 6")
            }
        }
    }
}
