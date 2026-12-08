package dev.boomgar.lifetap

import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.geometry.direction

/** The painter, touch dispatch and accessibility all use these same wedge centers. */
internal class DialRing(
    val inner: Float,
    val outer: Float,
    center: Pt,
    count: Int,
    private val startAngle: Float,
    button: (index: Int, position: Pt, radius: Float) -> Target,
) {
    val scale = (outer - inner) / TableMetrics.ringWidth
    private val sweep = 360f / count

    private fun ray(index: Float) = direction(startAngle + index * sweep)

    val buttons =
        List(count) { i ->
            button(i, center + ray(i.toFloat()) * ((inner + outer) / 2f), (outer - inner) / 2f)
        }

    /** The painted separator bisects the same two centers used by nearest(). */
    fun separatorDirection(index: Int) = ray(index + .5f)

    fun nearest(point: Pt) = buttons.minBy { (it.at - point).length() }
}
