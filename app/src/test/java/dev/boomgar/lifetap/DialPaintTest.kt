package dev.boomgar.lifetap

import android.graphics.Bitmap
import android.graphics.Canvas
import dev.boomgar.lifetap.LifeTapTheme.Dial
import dev.boomgar.lifetap.model.Game
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DialPaintTest {
    @Test
    fun confirmationsUseTheSharedRingSurfaceAndColorOnlyTheirSymbols() {
        val setup = Game.create(2)
        val playing = setup.start().dismissOpeningRoll()
        val name = CounterMenu(setup.players.first().id, name = CounterName("Mana"))
        val painter = TablePainter()
        val bitmap = Bitmap.createBitmap(448, 997, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val layouts =
            listOf(
                TableLayout(setup, 448f, 997f, outer = Action.DISABLE, outerProgress = 1f),
                TableLayout(setup, 448f, 997f, counterMenu = name, outerProgress = 1f),
                TableLayout(
                    playing,
                    448f,
                    997f,
                    menuProgress = 1f,
                    outer = Action.PENCIL,
                    outerProgress = 1f,
                ),
                TableLayout(
                    playing,
                    448f,
                    997f,
                    menuProgress = 1f,
                    outer = Action.RESTART,
                    outerProgress = 1f,
                ),
            )
        for (layout in layouts) {
            painter.draw(canvas, layout, emptyMap())
            val halves = layout.rings.single { it.buttons.size == 2 }
            for (button in halves.buttons) {
                val ink =
                    when (button.action) {
                        Action.CANCEL,
                        Action.COUNTER_CANCEL -> Dial.cancelInk
                        else -> Dial.confirmInk
                    }
                val x = button.at.x.roundToInt()
                val y = button.at.y.roundToInt()
                val pixels = IntArray(41 * 41)
                bitmap.getPixels(pixels, 0, 41, x - 20, y - 20, 41, 41)
                assertTrue("Missing symbol for ${button.action}", ink in pixels)
                assertEquals(Dial.ring, bitmap.getPixel(x, y + 20))
                assertEquals(Dial.ring, bitmap.getPixel(x, y - 20))
            }
        }
        bitmap.recycle()
    }
}
