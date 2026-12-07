package dev.boomgar.lifetap.geometry

import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardTest {
    private val w = 400f
    private val h = 890f

    private fun table(n: Int) = Board(w, h, n)

    @Test
    fun seatOrderMatchesClockwiseHitTesting() {
        val two = table(2)
        assertEquals(0, two.hit(Pt(200f, 10f)))
        assertEquals(1, two.hit(Pt(200f, 880f)))
        val three = table(3)
        assertEquals(0, three.hit(Pt(200f, 10f)))
        assertEquals(1, three.hit(Pt(350f, 600f)))
        assertEquals(2, three.hit(Pt(50f, 600f)))
        val four = table(4)
        assertEquals(
            listOf(0, 1, 2, 3),
            listOf(
                    Pt(10f, 10f),
                    Pt(390f, 10f),
                    Pt(390f, 880f),
                    Pt(10f, 880f),
                )
                .map(four::hit),
        )
    }

    @Test
    fun automaticDividersAdaptToMeasuredSizeWhileExplicitAnglesStayFixed() {
        val portrait = Board(w, h, 3, emptyList())
        val square = Board(w, w, 3, emptyList())
        assertNotEquals(portrait.angles, square.angles)
        square.sectors.forEach { assertEquals(w * w / 3, area(it), 1f) }
        assertEquals(portrait.angles, Board(w, w, 3, portrait.angles).angles)
    }

    @Test
    fun defaultSlicesFillTheEntireRectangleEqually() {
        for (n in 2..6) {
            val board = table(n)
            board.sectors.forEachIndexed { index, s ->
                checkFit(board, index, 0f, 1f)
                assertEquals(index, board.hit(s.center))
                assertEquals(w * h / n, area(s), 1f)
                assertEquals(board.angles, board.drag(index, board.ends[index]))
            }
        }
    }

    @Test
    fun twoSeatsTurnAsOneLineAndSnapToVerticalOrCorner() {
        val two = table(2)
        val rotated = two.drag(0, Pt(202f, 10f))
        assertEquals(listOf(270f, 90f), rotated)
        val vertical = Board(w, h, rotated)
        assertEquals(0, vertical.hit(Pt(300f, 400f)))
        assertEquals(1, vertical.hit(Pt(100f, 400f)))
        val corner = Board(w, h, two.drag(1, Pt(w - 1, h - 1)))
        assertEquals(Pt(w, h), corner.ends[1])
        assertEquals(Pt(0f, 0f), corner.ends[0])
        // Three corners plus the midpoint on the diagonal, with no duplicate vertices.
        assertEquals(4, corner.sectors[0].polygon.size)
        assertEquals(two.angles, two.drag(0, two.center))
    }

    @Test
    fun individualDividerSnapsAndCanReturnToDefault() {
        val base = table(4)
        val changed = base.drag(2, base.center + direction(32f) * 160f)
        assertEquals(listOf(180f, 270f, 30f, 90f), changed)
        assertEquals(base.angles, Board(w, h, changed).drag(2, Pt(w, 444f)))
    }

    @Test
    fun dragsNeverCrossAndKeepEverySeatUsable() {
        for (n in 3..6) {
            var board = table(n)
            for (step in 0 until 96) {
                val ray = step % n
                val angles =
                    board.drag(ray, board.center + direction((step * 137).toFloat()) * 200f)
                for (i in angles.indices) if (i != ray) assertEquals(board.angles[i], angles[i])
                board = Board(w, h, angles)
                assertEquals(w * h, board.sectors.sumOf { area(it).toDouble() }.toFloat(), 1f)
                board.sectors.forEachIndexed { i, s ->
                    assertTrue(s.holdsCircle(63.99f))
                    assertEquals(i, board.hit(s.center))
                    checkFit(board, i, (step % 8) * 45f, 1.2f)
                }
            }
        }
    }

    @Test
    fun rotatedContentClearsHubAndDividersAtEverySeatCount() {
        for ((width, height) in listOf(w to h, 412f to 915f, 900f to 410f)) {
            for (n in 2..6) {
                val board = Board(width, height, Board.defaults(n, width, height))
                for (i in 0 until n) for (angle in 0 until 360 step 15) {
                    checkFit(board, i, angle.toFloat(), if (angle % 2 == 0) .85f else 1.4f)
                }
            }
        }
    }

    @Test
    fun impossibleMarginsGiveAnEmptyBox() {
        val s = table(4).sectors.first()
        assertEquals(Box(s.center, 0f, 0f), s.fit(45f, margin = 500f))
    }

    @Test
    fun opposedSeatsStayCenteredWhenBothTouchTheHub() {
        val board = Board(412f, 915f, listOf(180f, 0f))
        board.sectors.forEachIndexed { index, sector ->
            val box = sector.fit(if (index == 0) 180f else 0f, 222f / 264, 10f, 42f)
            assertEquals(board.center.x, box.center.x, .01f)
        }
    }

    private fun area(s: Sector): Float =
        s.polygon.indices
            .sumOf { i ->
                val a = s.polygon[i]
                val b = s.polygon[(i + 1) % s.polygon.size]
                (a.x * b.y - a.y * b.x).toDouble()
            }
            .toFloat() / 2

    private fun checkFit(board: Board, index: Int, rotation: Float, aspect: Float) {
        val box = board.sectors[index].fit(rotation, aspect, margin = 6f, hubRadius = 42f)
        assertTrue(
            "Empty seat $index at $rotation in ${board.angles}",
            box.width > 55f && box.height > 55f,
        )
        assertEquals(aspect, box.width / box.height, .001f)
        val u = direction(rotation)
        val v = direction(rotation + 90f)
        for (x in listOf(-.5f, .5f)) for (y in listOf(-.5f, .5f)) {
            val corner = box.center + u * (x * box.width) + v * (y * box.height)
            assertEquals(index, board.hit(corner))
            assertTrue(
                corner.x in 5.99f..board.width - 5.99f && corner.y in 5.99f..board.height - 5.99f
            )
        }
        val delta = box.center - board.center
        assertTrue(
            hypot(
                (abs(delta.dot(u)) - box.width / 2).coerceAtLeast(0f),
                (abs(delta.dot(v)) - box.height / 2).coerceAtLeast(0f),
            ) >= 47.99f
        )
    }
}
