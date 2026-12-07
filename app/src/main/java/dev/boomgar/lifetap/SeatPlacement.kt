package dev.boomgar.lifetap

import dev.boomgar.lifetap.TableMetrics as M
import dev.boomgar.lifetap.geometry.*
import dev.boomgar.lifetap.model.*
import kotlin.math.*

/** Work in the player's axes with the origin permanently fixed at the area centroid. */
internal class SeatPlacement(
    board: Board,
    index: Int,
    private val player: Player,
    dividers: List<Target>,
) {
    private val sector = board.sectors[index]
    private val angle = player.rotation.toFloat()
    private val origin = Pt(0f, 0f)

    private fun local(p: Pt) = (p - sector.center).rotate(-angle)

    private fun screen(p: Pt) = sector.center + p.rotate(angle)

    private val room = Placement(sector.polygon.map(::local))
    private val hub = local(board.center)
    private val fixed =
        listOf(
            Obstacle(hub, clearance = M.hubClearance),
            Obstacle(local(Pt(board.center.x, M.cameraY)), clearance = M.cameraClearance),
        ) + dividers.map { Obstacle(local(it.at), clearance = M.dividerHitRadius) }

    private data class Group(val buttons: List<Target>, val width: Float, val height: Float)

    private data class Arrangement(
        val scale: Float,
        val unit: Float,
        val tools: Group,
        val at: Pt,
        val rotate: Pt,
    )

    fun layout(playing: Boolean, editing: Boolean): SeatLayout {
        val groups = toolGroups(playing)
        val fit = arrange(groups, playing)
        val scale = fit.scale
        val controls = buildList {
            fun button(action: Action, at: Pt, radius: Float = M.controlRadius * fit.unit) {
                add(Target(action, screen(at), radius, player.id, angle = angle))
            }
            if (!playing) {
                button(Action.NUMBER, origin, M.scoreHalfWidth * scale)
                button(Action.ROTATE, fit.rotate)
            }
            if (playing || editing) {
                val offset = M.signOffset * scale
                button(if (playing) Action.UP else Action.PRESET_UP, Pt(0f, -offset))
                button(if (playing) Action.DOWN else Action.PRESET_DOWN, Pt(0f, offset))
            }
            for (t in fit.tools.buttons) add(
                t.copy(at = screen(fit.at + t.at * fit.unit), radius = t.radius * fit.unit)
            )
        }
        return SeatLayout(sector.center, M.scoreSize * scale, angle, controls)
    }

    // Reserve the inline buttons even when hidden. Opening the editor cannot move the
    // tools or resize the digits. On a straight edge the nearest free spot flanks the hub.
    private fun arrange(groups: List<Group>, playing: Boolean): Arrangement {
        // Keep controls at full size where possible. Narrow diagonal wedges can need
        // a smaller cluster, especially with partners or a pinned counter.
        var best: Arrangement? = null
        var bestCost = Float.POSITIVE_INFINITY
        var largestFit = 0f
        for (step in 36 downTo 4) {
            val scale = step / 20f
            if (scale < largestFit * .55f) break
            // If the full-size cluster only fits beyond the digits, also try a more compact row.
            val unit = min(if (scale < largestFit * .85f) .85f else 1f, scale + .24f)
            val margin = M.edgeMargin * unit / 2
            val w = M.scoreHalfWidth * scale
            val h = M.signOffset * scale + M.controlRadius * unit
            val score = Obstacle(origin, h = h - w, clearance = w + margin)
            if (!room.fits(score, fixed)) continue
            val obstacles = fixed + score
            val candidates = groups.mapNotNull { group ->
                val gw = group.width * unit / 2
                val gh = group.height * unit / 2
                val at =
                    room.nearest(hub, gw + margin, gh + margin, obstacles) ?: return@mapNotNull null
                val rotate =
                    if (playing) origin
                    else {
                        val occupied = obstacles + Obstacle(at, gw, gh, margin)
                        val r = M.minimumHitRadius * unit + margin
                        listOf(1f, -1f)
                            .mapNotNull { side ->
                                val preferred = Pt(side * (w + r + margin), 0f)
                                room.nearest(preferred, r, r, occupied)?.let {
                                    it to (it - preferred).length()
                                }
                            }
                            .minByOrNull { it.second }
                            ?.first ?: return@mapNotNull null
                    }
                Arrangement(scale, unit, group, at, rotate)
            }
            val candidate = candidates.minByOrNull { (it.at - hub).length() } ?: continue
            // Trade a little type size for keeping the tools on the inner side of the
            // number. Stop as soon as they fit there, to keep divider drags inexpensive.
            if (best == null) largestFit = scale
            val distance = (candidate.at - hub).length()
            val cost = distance - scale * M.scoreSize * 2f
            if (cost < bestCost) {
                bestCost = cost
                best = candidate
            }
            if (distance < hub.length() * .78f) break
        }
        // During measurement Android may request accessibility nodes for a 1 px view.
        return best ?: Arrangement(.2f, .4f, groups.last(), hub * .5f, Pt(60f, 0f))
    }

    private fun toolGroups(playing: Boolean): List<Group> {
        fun tool(action: Action, commander: Int = -1, caption: String = "") =
            Target(action, origin, M.controlRadius, player.id, commander, angle, caption)
        val crowns = player.commanders
        val row = buildList {
            if (!playing) {
                if (crowns.isNotEmpty()) add(tool(Action.LESS))
                add(
                    tool(
                        Action.COMMANDERS,
                        caption = if (crowns.size > 1) crowns.size.toString() else "",
                    )
                )
                add(tool(Action.MORE))
            } else {
                crowns.take(2).forEachIndexed { i, c ->
                    add(tool(Action.CROWN, c.id, if (crowns.size > 1) (i + 1).toString() else ""))
                }
                if (crowns.size > 2) add(tool(Action.COMMANDERS, caption = "+"))
            }
        }
        val badge =
            player.visibleCounter
                ?.let { CounterCatalog.resolve(it).badge(player.counters.getValue(it)) }
                .orEmpty()
        val counters = tool(Action.COUNTERS, caption = badge)
        val width = if (badge.isEmpty()) M.controlStep else M.counterWidth
        val span = row.size * M.controlStep
        fun crownsAt(x: Float, y: Float) = row.mapIndexed { i, t ->
            t.copy(at = Pt(x + (i + .5f) * M.controlStep, y))
        }
        return buildList {
            val total = span + width
            add(
                Group(
                    crownsAt(-total / 2, 0f) + counters.copy(at = Pt(span / 2, 0f)),
                    total,
                    M.controlStep,
                )
            )
            if (row.size > 1) {
                // A column fits the point of a narrow slice. Keep glyphs facing the player.
                val column = row.mapIndexed { i, t ->
                    t.copy(at = Pt(0f, span / 2 - (i + 1) * M.controlStep))
                }
                add(
                    Group(
                        column + counters.copy(at = Pt(0f, span / 2)),
                        width,
                        span + M.controlStep,
                    )
                )
            }
            if (row.isNotEmpty())
                for (side in listOf(1f, -1f)) {
                    val dy = side * M.controlStep / 2
                    add(
                        Group(
                            crownsAt(-span / 2, -dy) + counters.copy(at = Pt(0f, dy)),
                            max(span, width),
                            2 * M.controlStep,
                        )
                    )
                }
        }
    }
}
