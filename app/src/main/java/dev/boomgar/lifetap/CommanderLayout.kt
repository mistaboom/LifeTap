package dev.boomgar.lifetap

import dev.boomgar.lifetap.TableMetrics as M
import dev.boomgar.lifetap.geometry.*
import kotlin.math.*

/** Turn the actual tap targets with the digits. Never change the saved seat orientation. */
internal fun SeatLayout.linkTo(
    source: Target,
    board: Board,
    index: Int,
    progress: Float,
    rotateTotals: Boolean,
): SeatLayout {
    val polygon = board.sectors[index].polygon
    val flags = controls.filter { it.action == Action.DAMAGE_TOTAL }
    val signs = controls.filter { it.action == Action.UP || it.action == Action.DOWN }
    if (signs.isEmpty() || signs.first().id == source.id)
        return copy(controls = listOf(source) + flags)

    val targetAngle = if (rotateTotals) source.angle else rotation
    val turn = (targetAngle - rotation + 540f) % 360f - 180f
    val facing = if (progress == 1f) targetAngle else rotation + turn * progress
    val turned = turnFlags(flags, facing, board, polygon)
    val axis = direction(facing + 90f)
    val initial = size / M.scoreSize
    // A capsule is a line segment with a disk swept along it. Project that shape onto
    // each edge normal to keep it inside even a narrow wedge while the digits rotate.
    var scale = initial + (max(initial, 1.15f) - initial) * progress
    val spine = M.signOffset + M.controlRadius - M.scoreHalfWidth
    for (i in polygon.indices) {
        val a = polygon[i]
        val edge = polygon[(i + 1) % polygon.size] - a
        val normal = Pt(-edge.y, edge.x) * (1f / edge.length())
        val clearance = abs(normal.dot(number - a)) - M.edgeMargin / 2f
        scale = min(scale, clearance / (M.scoreHalfWidth + spine * abs(normal.dot(axis))))
    }
    // Keep the pill clear of damage totals and the fading counter throughout the turn.
    val fading = controls.filter {
        it.action == Action.COUNTERS || it.action == Action.COUNTER_VALUE
    }
    for (tool in turned + fading) {
        val ray = tool.at - number
        val distance = ray.length()
        if (distance <= 0f) continue
        val unit = ray * (1f / distance)
        val support = M.scoreHalfWidth + spine * abs(unit.dot(axis))
        val extra = tool.extension * abs(unit.dot(direction(tool.angle)))
        val clearScale = (distance - tool.radius - extra - M.edgeMargin / 2f) / support
        scale = min(scale, clearScale)
    }
    scale = scale.coerceAtLeast(.05f)
    return copy(
        size = scale * M.scoreSize,
        rotation = facing,
        controls =
            signs.map { sign ->
                val side = if (sign.action == Action.UP) -1f else 1f
                val originalDistance = (sign.at - number).length()
                val distance =
                    originalDistance + (M.signOffset * scale - originalDistance) * progress
                sign.copy(
                    at = number + axis * (side * distance),
                    radius = sign.radius + (M.controlRadius * scale - sign.radius) * progress,
                    angle = facing,
                    commander = source.commander,
                )
            } + turned,
    )
}

/**
 * Leave each damage flag anchored in its row while it turns toward the dealer. A quarter turn can
 * point a long cap at the rim or another row, so shorten the flag just enough to clear both. The
 * original fit returns as the flag turns back.
 */
private fun turnFlags(
    flags: List<Target>,
    facing: Float,
    board: Board,
    polygon: List<Pt>,
): List<Target> {
    if (flags.isEmpty()) return flags
    val axis = direction(facing)
    val limits = Placement(polygon, board.cornerLimits { it }).contain(listOf(Obstacle(Pt(0f, 0f))))
    val camera = Pt(board.center.x, M.cameraY)
    return flags.map { flag ->
        var radius = flag.radius
        for ((normal, limit) in limits) {
            val available = normal.dot(flag.at) - limit
            radius = min(radius, available / (1f + M.flagExtension * abs(normal.dot(axis))))
        }
        // In the new axes the distance between two capsule spines is the distance
        // between their centers after removing their combined horizontal reach.
        fun clear(delta: Pt, fixedRadius: Float, count: Int) {
            val local = delta.rotate(-facing)
            fun fits(r: Float): Boolean {
                val dx = max(0f, abs(local.x) - count * M.flagExtension * r)
                return hypot(dx, local.y) >= count * r + fixedRadius
            }
            if (fits(radius)) return
            var low = 0f
            var high = radius
            repeat(12) {
                val mid = (low + high) * .5f
                if (fits(mid)) low = mid else high = mid
            }
            radius = low
        }
        clear(camera - flag.at, M.cameraClearance, 1)
        for (other in flags) if (other !== flag) clear(other.at - flag.at, M.flagSpacing / 2f, 2)
        flag.copy(radius = radius.coerceAtLeast(0f), angle = facing)
    }
}
