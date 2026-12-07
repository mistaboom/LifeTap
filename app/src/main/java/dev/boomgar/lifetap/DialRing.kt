package dev.boomgar.lifetap

import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.geometry.direction

/** The painter, touch dispatch and accessibility all use these same wedge centers. */
internal class DialRing(
    val inner: Float,
    val outer: Float,
    center: Pt,
    count: Int,
    startAngle: Float,
    button: (index: Int, position: Pt, radius: Float) -> Target,
) {
    val scale = (outer - inner) / TableMetrics.ringWidth
    val buttons =
        List(count) { i ->
            val angle = startAngle + i * 360f / count
            button(i, center + direction(angle) * ((inner + outer) / 2f), (outer - inner) / 2f)
        }

    fun nearest(point: Pt) = buttons.minBy { (it.at - point).length() }
}
