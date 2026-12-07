package dev.boomgar.lifetap

import dev.boomgar.lifetap.geometry.Pt
import kotlin.math.*

/** Shared bounds for setup, commander damage, touch input and the ends of the bridges. */
internal data class ScorePill(
    val center: Pt,
    val angle: Float,
    val width: Float,
    val height: Float,
) {
    val corner = min(width, height) * TableMetrics.pillRoundness

    fun contains(point: Pt): Boolean {
        val local = (point - center).rotate(-angle)
        return hypot(
            max(0f, abs(local.x) - width + corner),
            max(0f, abs(local.y) - height + corner),
        ) <= corner
    }

    fun extent(direction: Pt): Float {
        val local = direction.rotate(-angle)
        return abs(local.x) * (width - corner) + abs(local.y) * (height - corner) + corner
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
