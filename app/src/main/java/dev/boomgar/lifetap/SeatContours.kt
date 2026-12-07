package dev.boomgar.lifetap

import android.graphics.Path
import dev.boomgar.lifetap.geometry.Board

/** Reuse the same contours as totals change and highlights animate on a fixed board. */
internal class SeatContours(private val inset: Float = 0f) {
    private var board: Board? = null
    private var radii: FloatArray? = null
    private var paths = emptyList<Path>()

    fun pathsFor(board: Board, cornerRadii: FloatArray?): List<Path> {
        if (this.board === board && radii.contentEquals(cornerRadii)) return paths
        this.board = board
        radii = cornerRadii?.copyOf()

        // Shrink each radius by the same distance as the straight edges. Intersect before
        // stroking so the line follows the physical corner even when a divider cuts across it.
        val display = cornerRadii?.let { corners ->
            Path().apply {
                addRoundRect(
                    inset,
                    inset,
                    board.width - inset,
                    board.height - inset,
                    FloatArray(8) { (corners[it] - inset).coerceAtLeast(0f) },
                    Path.Direction.CW,
                )
            }
        }
        paths =
            board.sectors.map { seat ->
                val points = seat.inset(inset)
                Path().apply {
                    if (points.isEmpty()) return@apply
                    moveTo(points.first().x, points.first().y)
                    for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
                    close()
                    if (display != null) op(display, Path.Op.INTERSECT)
                }
            }
        return paths
    }
}
