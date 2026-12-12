package dev.boomgar.lifetap

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import dev.boomgar.lifetap.geometry.Pt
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
        val inset = LifeTapTheme.Board.highlightInset
        val half = LifeTapTheme.Board.highlightWidth / 2f
        for (degree in start..start + 90) {
            val angle = Math.toRadians(degree.toDouble())
            fun sample(inset: Float) =
                pixel(
                    cx + (radius - inset) * cos(angle).toFloat(),
                    cy + (radius - inset) * sin(angle).toFloat(),
                )
            assertEquals("Broken outline at $degree degrees", color, sample(inset))
            for (side in listOf(-1f, 1f)) {
                assertEquals(color, sample(inset + side * (half - 1f)))
                assertNotEquals(color, sample(inset + side * (half + 1f)))
            }
        }
    }

    // Magnify one upright label so even a small underline forms a separate band of ink.
    // Crop to just under one em to exclude neighboring controls and the FIRST badge.
    private fun bands(
        layout: TableLayout,
        roll: RollFrame?,
        ink: Int,
        center: Pt = layout.seats.last().number,
        size: Float = layout.seats.last().size,
    ): Int {
        val image = Bitmap.createBitmap(124, 124, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        canvas.translate(62f, 62f)
        canvas.scale(128f / size, 128f / size)
        canvas.translate(-center.x, -center.y)
        painter.draw(canvas, layout, emptyMap(), roll)
        val rows =
            (0 until image.height).map { row ->
                (0 until image.width).any { col -> image.getPixel(col, row) == ink }
            }
        image.recycle()
        return rows.zipWithNext().count { (a, b) -> !a && b }
    }

    @Test
    fun twentyFiveStaysUnmarkedFromSetupThroughPlay() {
        val setup = Game.create(2, startingLife = 25)
        val ink = LifeTapTheme.default.tint(setup.players.last()).ink
        assertEquals(1, bands(TableLayout(setup, 448f, 997f), null, ink))
        assertEquals(
            1,
            bands(TableLayout(setup.start().dismissOpeningRoll(), 448f, 997f), null, ink),
        )
    }

    @Test
    fun sixStaysUnmarkedForLifeAndOpeningRolls() {
        val playing = Game.create(2, startingLife = 6).copy(playing = true)
        val layout = TableLayout(playing, 448f, 997f)
        val ink = LifeTapTheme.default.tint(playing.players.last()).ink
        val values = mapOf(1 to 3, 2 to 6)
        assertEquals(1, bands(layout, null, ink))
        assertEquals(1, bands(layout, RollFrame(values, null), ink))
        assertEquals(1, bands(layout, RollFrame(values, 2), LifeTapTheme.default.ink))
    }

    @Test
    fun commanderDamageIsUnmarked() {
        val playing = Game.create(2).copy(playing = true)
        val source = playing.players.first().commanders.single().id
        val layout = TableLayout(playing.setDamage(source, 2, 6), 448f, 997f)
        val damage = layout.seats.last().controls.single { it.action == Action.DAMAGE_TOTAL }
        val number = damage.at + Pt(damage.extension, 0f).rotate(damage.angle)
        assertEquals(
            1,
            bands(
                layout,
                null,
                LifeTapTheme.default.tint(playing.players.first()).ink,
                number,
                damage.radius * 1.12f,
            ),
        )
    }

    @Test
    fun diceRingUnderlinesSixButLeavesFourUnmarked() {
        fun resultBands(value: Int): Int {
            // The d10 is upright at the bottom of the ring.
            val layout =
                TableLayout(
                    game,
                    448f,
                    997f,
                    menuProgress = 1f,
                    outer = Action.DICE,
                    outerProgress = 1f,
                    dieResult = DieResult(10, value),
                )
            val die = layout.outerButtons.single { it.sides == 10 }
            return bands(
                layout,
                null,
                LifeTapTheme.default.base,
                die.at,
                LifeTapTheme.Text.dieResult,
            )
        }
        assertEquals(2, resultBands(6))
        assertEquals(1, resultBands(4))
    }

    @Test
    fun winningSeatFollowsBothPixelCornersAndTheStraightEdgeBetweenThem() {
        val image = render(FloatArray(8) { radius })
        val color = LifeTapTheme.default.ink
        assertEquals(Color.TRANSPARENT, image.getPixel(0, 0))
        image.assertArc(radius, radius, radius, 180, color)
        image.assertArc(radius, table.board.height - radius, radius, 90, color)
        assertEquals(color, image.pixel(LifeTapTheme.Board.highlightInset, table.board.center.y))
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
            LifeTapTheme.default.ink,
        )
        topImage.recycle()
        val bottomImage = render(radii, winner = 2)
        bottomImage.assertArc(
            table.board.width - bottom,
            table.board.height - bottom,
            bottom,
            0,
            LifeTapTheme.default.ink,
        )
        bottomImage.recycle()
    }

    @Test
    fun squareDisplaysUseTheSameInsetOnTheScreenAndDividerEdges() {
        val image = render(null)
        val inset = LifeTapTheme.Board.highlightInset
        val color = LifeTapTheme.default.ink
        assertNotEquals(color, image.pixel(2f, 2f))
        assertEquals(color, image.pixel(inset, inset))
        assertEquals(color, image.pixel(table.board.center.x - inset, 180f))
        assertNotEquals(color, image.pixel(table.board.center.x - 2f, 180f))
        image.recycle()
    }
}
