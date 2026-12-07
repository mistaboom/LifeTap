package dev.boomgar.lifetap

import dev.boomgar.lifetap.TableMetrics as M
import dev.boomgar.lifetap.geometry.*
import dev.boomgar.lifetap.model.Player
import kotlin.math.*

/** Cycle additional partners through the same two crown positions without moving the board. */
internal fun SeatLayout.showPair(player: Player, offset: Int): SeatLayout {
    if (offset == 0 || player.commanders.size <= 2) return this
    var index = offset
    return copy(
        controls =
            controls.map { t ->
                if (t.action != Action.CROWN) t
                else {
                    val i = index++ % player.commanders.size
                    t.copy(commander = player.commanders[i].id, caption = (i + 1).toString())
                }
            }
    )
}

/** Turn the actual tap targets with the digits. Never change the saved seat orientation. */
internal fun SeatLayout.linkTo(
    source: Target,
    polygon: List<Pt>,
    receiving: Target?,
    progress: Float,
): SeatLayout {
    val signs = controls.filter { it.action == Action.UP || it.action == Action.DOWN }
    if (signs.isEmpty() || signs.first().id == source.id) return copy(controls = listOf(source))

    val turn = (source.angle - rotation + 540f) % 360f - 180f
    val facing = if (progress == 1f) source.angle else rotation + turn * progress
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
    // The receiving crown and the counter row stay in place while the pill turns.
    // Bound its projection toward each visible circle, including the wider pinned counter.
    for (tool in controls) {
        if (
            tool != receiving &&
                tool.action != Action.COUNTERS &&
                tool.action != Action.DAMAGE_TOTAL
        )
            continue
        val ray = tool.at - number
        val distance = ray.length()
        if (distance <= 0f) continue
        val unit = ray * (1f / distance)
        val support = M.scoreHalfWidth + spine * abs(unit.dot(axis))
        val extra =
            if (tool.action == Action.COUNTERS && tool.caption.isNotEmpty())
                .7f * tool.radius * abs(unit.dot(direction(tool.angle)))
            else 0f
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
            },
    )
}
