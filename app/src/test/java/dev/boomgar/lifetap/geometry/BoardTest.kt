package dev.boomgar.lifetap.geometry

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
    fun fingerNoiseBetweenStopsKeepsTheActiveDivider() {
        val board = table(4)
        fun drag(degrees: Float, active: Float) =
            board.drag(2, board.center + direction(degrees) * 160f, active)[2]
        assertEquals(0f, drag(8f, 0f))
        assertEquals(15f, drag(9f, 0f))
        assertEquals(15f, drag(7f, 15f))
        assertEquals(0f, drag(6f, 15f))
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
                }
            }
        }
    }

    @Test
    fun tPartitionHasOneHalfAndTwoQuarterRectangleCentroids() {
        // A straight divider through the hub leaves one wide seat and two quarter seats.
        val board = Board(w, h, listOf(180f, 0f, 90f))
        val expected = listOf(Pt(w / 2, h / 4), Pt(3 * w / 4, 3 * h / 4), Pt(w / 4, 3 * h / 4))
        board.sectors.forEachIndexed { i, sector ->
            assertEquals(expected[i].x, sector.center.x, .001f)
            assertEquals(expected[i].y, sector.center.y, .001f)
            assertEquals(i, board.hit(sector.center))
            assertEquals(w * h / (if (i == 0) 2 else 4), area(sector), 1f)
        }
    }

    @Test
    fun diagonalHalvesHaveTriangleCentroidsEvenWithTheHubOnAnEdge() {
        val base = table(2)
        val board = Board(w, h, base.drag(1, Pt(w, h)))
        val topRight = board.sectors.first().center
        val bottomLeft = board.sectors.last().center
        assertEquals(2 * w / 3, topRight.x, .001f)
        assertEquals(h / 3, topRight.y, .001f)
        assertEquals(w / 3, bottomLeft.x, .001f)
        assertEquals(2 * h / 3, bottomLeft.y, .001f)
    }

    @Test
    fun partitionsPreserveAreaAndCentroidAcrossScreenShapes() {
        for ((width, height) in listOf(412f to 915f, 900f to 410f, 500f to 500f)) {
            for (n in 2..6) {
                val base = Board(width, height, n)
                val adjusted =
                    Board(width, height, base.drag(0, base.center + direction(210f) * 100f))
                for (board in listOf(base, adjusted)) {
                    var total = 0f
                    var weighted = Pt(0f, 0f)
                    board.sectors.forEachIndexed { i, sector ->
                        val area = area(sector)
                        assertTrue(area > 0f)
                        assertEquals(i, board.hit(sector.center))
                        total += area
                        weighted += sector.center * area
                    }
                    assertEquals(width * height, total, 1f)
                    assertEquals(board.center.x, weighted.x / total, .001f)
                    assertEquals(board.center.y, weighted.y / total, .001f)
                }
            }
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
}
