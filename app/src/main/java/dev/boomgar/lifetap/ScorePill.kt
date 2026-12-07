package dev.boomgar.lifetap

import dev.boomgar.lifetap.geometry.Pt
import kotlin.math.*

/** Shared bounds for setup, commander damage and touch input. */
internal data class ScorePill(
    val center: Pt,
    val angle: Float,
    val width: Float,
    val height: Float,
) {
    val corner = min(width, height) * TableMetrics.pillRoundness

    private fun containsLocal(x: Float, y: Float) =
        hypot(max(0f, abs(x) - width + corner), max(0f, abs(y) - height + corner)) <= corner

    fun contains(point: Pt): Boolean {
        val local = (point - center).rotate(-angle)
        return containsLocal(local.x, local.y)
    }

    /** The segment from the center to an outside crown crosses this convex pill exactly once. */
    fun edgeToward(crown: Pt): Pt {
        val ray = crown - center
        val local = ray.rotate(-angle)
        var inside = 0f
        var outside = 1f
        // Reuse the hit shape so the line ends flush with both straight sides and rounded ends.
        repeat(16) {
            val t = (inside + outside) / 2f
            if (containsLocal(local.x * t, local.y * t)) inside = t else outside = t
        }
        return center + ray * inside
    }
}

internal fun SeatLayout.scorePill(): ScorePill? {
    val up =
        controls.firstOrNull { it.action == Action.PRESET_UP || it.action == Action.UP }
            ?: return null
    val down =
        controls.firstOrNull { it.action == Action.PRESET_DOWN || it.action == Action.DOWN }
            ?: return null
    val w = TableMetrics.scoreHalfWidth * size / TableMetrics.scoreSize
    val top = (up.at - number).rotate(-rotation).y - up.radius + TableMetrics.pillInset
    val bottom = (down.at - number).rotate(-rotation).y + down.radius - TableMetrics.pillInset
    val center = number + Pt(0f, (top + bottom) / 2f).rotate(rotation)
    return ScorePill(center, rotation, w, (bottom - top) / 2f)
}
