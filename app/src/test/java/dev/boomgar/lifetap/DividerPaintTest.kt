package dev.boomgar.lifetap

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.graphics.ColorUtils
import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.geometry.direction
import dev.boomgar.lifetap.model.Game
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DividerPaintTest {
    private val painter = TablePainter()

    // Magnify a small patch without rotating it. Probe both edges along the normal, leaving
    // two pixels for antialiasing so diagonal lines and arcs are measured the same way.
    private fun assertDivider(
        table: TableLayout,
        point: Pt,
        normal: Pt,
        width: Float = LifeTapTheme.Board.dividerStroke,
        ink: Int = table.theme.divider,
    ) {
        val scale = 12f
        val half = width / 2f
        val center = ((half + 1f) * scale).roundToInt()
        val size = 2 * center + 1
        val image = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(image)
            canvas.translate(center + .5f, center + .5f)
            canvas.scale(scale, scale)
            canvas.translate(-point.x, -point.y)
            painter.draw(canvas, table, emptyMap())
            fun pixel(offset: Float) =
                image.getPixel(
                    center + (normal.x * offset * scale).roundToInt(),
                    center + (normal.y * offset * scale).roundToInt(),
                )
            val where = "${table.game.players.size} seats, radius ${table.outerRadius}, at $point"
            assertEquals(where, ink, pixel(0f))
            for (side in listOf(-1f, 1f)) {
                assertEquals(where, ink, pixel(side * (half - 2f / scale)))
                assertNotEquals(where, ink, pixel(side * (half + 2f / scale)))
            }
        } finally {
            image.recycle()
        }
    }

    @Test
    fun horizontalVerticalAndDiagonalSeatLinesKeepTheirWidth() {
        for (count in Game.MIN_PLAYERS..Game.MAX_PLAYERS) {
            val game = Game.create(count).start().dismissOpeningRoll()
            for ((width, height) in listOf(400f to 800f, 800f to 400f)) {
                val table = TableLayout(game, width, height, theme = LifeTapTheme.byId("blackout"))
                for (angle in table.board.angles) {
                    val point = table.board.center + direction(angle) * 120f
                    assertDivider(table, point, direction(angle + 90f))
                }
            }
        }
    }

    @Test
    fun interiorCirclesAndSpokesShareTheFainterDivider() {
        val game = Game.create(2).start().dismissOpeningRoll()
        val table =
            TableLayout(
                game,
                320f,
                720f,
                menuProgress = 1f,
                outer = Action.PENCIL,
                outerProgress = 1f,
            )
        val ink = ColorUtils.compositeColors(table.theme.separator(), table.theme.ring)
        val width = LifeTapTheme.Board.separatorWidth
        val center = table.hub.at
        val ray = table.rings.first().separatorDirection(1)
        val middle = (table.hub.radius + table.menuRadius) / 2f
        assertDivider(table, center + ray * middle, Pt(-ray.y, ray.x), width, ink)
        assertDivider(table, center + ray * table.menuRadius, ray, width, ink)
    }

    @Test
    fun startHubAndExpandedRimsMatchSeatLinesEvenOnAScaledDialAndDimmedBoard() {
        val setup = Game.create(2)
        val game = setup.start().dismissOpeningRoll()
        val theme = LifeTapTheme.byId("cyberpunk")
        val w = 320f
        val h = 720f
        val tables =
            listOf(
                TableLayout(setup, w, h, theme = theme),
                TableLayout(game, w, h, theme = theme),
                TableLayout(game, w, h, menuProgress = 1f, theme = theme),
                TableLayout(
                    game,
                    w,
                    h,
                    menuProgress = 1f,
                    outer = Action.PENCIL,
                    outerProgress = 1f,
                    theme = theme,
                ),
                TableLayout(
                    game,
                    w,
                    h,
                    counterMenu = CounterMenu(game.players.first().id),
                    outerProgress = 1f,
                    theme = theme,
                ),
            )
        for (table in tables) {
            val normal = direction(30f)
            assertDivider(table, table.hub.at + normal * table.outerRadius, normal)
            if (table.game.playing) assertDivider(table, table.hub.at + Pt(144f, 0f), Pt(0f, 1f))
        }
    }
}
