package dev.boomgar.lifetap

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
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

    private fun render(radii: FloatArray?, recipient: Int? = null): Bitmap {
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
            recipient?.let { table.seat(it).number },
            recipient?.let { game.players.last().commanders.first().id },
            emptyMap(),
            if (recipient == null) RollFrame(mapOf(1 to 6, 2 to 11, 3 to 19), 3) else null,
            radii,
        )
        return bitmap
    }

    private fun Bitmap.pixel(x: Float, y: Float) =
        getPixel((x * pixelsPerDp).roundToInt(), (y * pixelsPerDp).roundToInt())

    private fun Bitmap.assertArc(cx: Float, cy: Float, radius: Float, start: Int, color: Int) {
        // Both highlights have at least 4 dp of visible stroke inside the physical edge.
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
    fun commanderTargetUsesTheCorrectRadiusForEachRightCorner() {
        val bottom = 29f
        val radii = floatArrayOf(0f, 0f, radius, radius, bottom, bottom, 0f, 0f)
        val topImage = render(radii, recipient = 1)
        topImage.assertArc(
            table.board.width - radius,
            radius,
            radius,
            270,
            game.players[0].tint.ink,
        )
        topImage.recycle()
        val bottomImage = render(radii, recipient = 2)
        bottomImage.assertArc(
            table.board.width - bottom,
            table.board.height - bottom,
            bottom,
            0,
            game.players[1].tint.ink,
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
