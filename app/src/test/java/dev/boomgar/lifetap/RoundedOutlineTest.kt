package dev.boomgar.lifetap

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import dev.boomgar.lifetap.model.Game
import java.io.File
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RoundedOutlineTest {
    private val pixelsPerDp = 2.25f
    private val radius = 115f / pixelsPerDp
    private val game = pixelTable().copy(playing = true)
    private val table = TableLayout(game, 448f, 997f)
    private val painter = TablePainter()

    private fun render(radii: FloatArray?, winner: Int = 3): Bitmap {
        val w = table.board.width
        val h = table.board.height
        val bitmap =
            Bitmap.createBitmap(
                (w * pixelsPerDp).roundToInt(),
                (h * pixelsPerDp).roundToInt(),
                Bitmap.Config.ARGB_8888,
            )
        val canvas = Canvas(bitmap)
        canvas.scale(pixelsPerDp, pixelsPerDp)
        // Simulate the physical mask independently of the painter. A rectangular stroke
        // would disappear from the visible screen halfway around each arc.
        if (radii != null)
            canvas.clipPath(
                Path().apply {
                    addRoundRect(0f, 0f, w, h, radii, Path.Direction.CW)
                }
            )
        painter.draw(
            canvas,
            table,
            emptyMap(),
            RollFrame(mapOf(1 to 6, 2 to 11, 3 to 12) + (winner to 19), winner),
            radii,
        )
        return bitmap
    }

    private fun Bitmap.pixel(x: Float, y: Float) =
        getPixel((x * pixelsPerDp).roundToInt(), (y * pixelsPerDp).roundToInt())

    private fun Bitmap.assertArc(cx: Float, cy: Float, radius: Float, start: Int, color: Int) {
        // The highlight has at least 4 dp of visible stroke inside the physical edge.
        for (degree in start..start + 90) {
            val angle = Math.toRadians(degree.toDouble())
            fun sample(inset: Float) =
                pixel(
                    cx + (radius - inset) * cos(angle).toFloat(),
                    cy + (radius - inset) * sin(angle).toFloat(),
                )
            assertEquals("Broken outline at $degree degrees", color, sample(2f))
            assertNotEquals("Outline too thick at $degree degrees", color, sample(8f))
        }
    }

    // The bottom seat is upright. An underline adds a separate horizontal band of ink.
    private fun bands(layout: TableLayout, roll: RollFrame?, ink: Int): Int {
        val seat = layout.seats.last()
        val image = Bitmap.createBitmap(448, 997, Bitmap.Config.ARGB_8888)
        painter.draw(Canvas(image), layout, emptyMap(), roll)
        val x = seat.number.x.roundToInt()
        val y = seat.number.y.roundToInt()
        // Stop above the FIRST badge, which begins at 0.51 times the text size.
        val half = (seat.size * .49f).roundToInt()
        val rows =
            (y - half..y + half).map { row ->
                (x - half..x + half).any { col -> image.getPixel(col, row) == ink }
            }
        image.recycle()
        return rows.zipWithNext().count { (a, b) -> !a && b }
    }

    @Test
    fun setupLeavesTwentyFiveUnmarkedAndPlayRestoresItsUnderline() {
        val setup = Game.create(2, startingLife = 25)
        val ink = setup.players.last().tint.ink
        assertEquals(1, bands(TableLayout(setup, 448f, 997f), null, ink))
        assertEquals(
            2,
            bands(TableLayout(setup.start().dismissOpeningRoll(), 448f, 997f), null, ink),
        )
    }

    @Test
    fun sixHasASeparateUnderlineOnlyDuringOrdinaryPlay() {
        val playing = Game.create(2, startingLife = 6).copy(playing = true)
        val layout = TableLayout(playing, 448f, 997f)
        val ink = playing.players.last().tint.ink
        val values = mapOf(1 to 3, 2 to 6)
        assertEquals(2, bands(layout, null, ink))
        assertEquals(1, bands(layout, RollFrame(values, null), ink))
        assertEquals(1, bands(layout, RollFrame(values, 2), LifeTapTheme.Board.ivory))
    }

    @Test
    fun winningSeatFollowsBothPixelCornersAndTheStraightEdgeBetweenThem() {
        val image = render(FloatArray(8) { radius })
        val color = LifeTapTheme.Board.ivory
        assertEquals(Color.TRANSPARENT, image.getPixel(0, 0))
        image.assertArc(radius, radius, radius, 180, color)
        image.assertArc(radius, table.board.height - radius, radius, 90, color)
        assertEquals(color, image.pixel(2f, table.board.center.y))
        val file = File("build/reports/table-preview/pixel-rounded.png")
        file.parentFile!!.mkdirs()
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        image.recycle()
    }

    @Test
    fun winnerUsesTheCorrectRadiusForEachRightCorner() {
        val bottom = 29f
        val radii = floatArrayOf(0f, 0f, radius, radius, bottom, bottom, 0f, 0f)
        val topImage = render(radii, winner = 1)
        topImage.assertArc(
            table.board.width - radius,
            radius,
            radius,
            270,
            LifeTapTheme.Board.ivory,
        )
        topImage.recycle()
        val bottomImage = render(radii, winner = 2)
        bottomImage.assertArc(
            table.board.width - bottom,
            table.board.height - bottom,
            bottom,
            0,
            LifeTapTheme.Board.ivory,
        )
        bottomImage.recycle()
    }

    @Test
    fun squareDisplaysRetainTheOriginalOutline() {
        val image = render(null)
        assertEquals(LifeTapTheme.Board.ivory, image.pixel(2f, 2f))
        image.recycle()
    }
}
