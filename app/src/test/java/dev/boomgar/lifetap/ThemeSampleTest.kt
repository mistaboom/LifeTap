package dev.boomgar.lifetap

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import dev.boomgar.lifetap.LifeTapTheme.Samples
import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.model.Game
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemeSampleTest {
    @Test
    fun selectedSamplesShowTheJoiningOrderAndFitEntirelyInsideTheirOwnWedges() {
        val setup = Game.create(4)
        val pickers =
            listOf(setup, setup.start().dismissOpeningRoll()).map { game ->
                TableLayout(
                    game,
                    448f,
                    997f,
                    menuProgress = if (game.playing) 1f else 0f,
                    outer = Action.THEMES,
                    outerProgress = 1f,
                )
            }
        // Draw each selected sample on transparency so its text, check and border are all
        // included when testing the painted footprint against the actual touch boundaries.
        val image = Bitmap.createBitmap(128, 96, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image).apply { translate(64f, 48f) }
        val pixels = IntArray(image.width * image.height)
        for (theme in LifeTapTheme.themes) {
            image.eraseColor(Color.TRANSPARENT)
            ThemePainter(theme).sample(canvas, theme)
            val step = Samples.width / theme.palette.size
            theme.palette.forEachIndexed { i, tint ->
                val x = (64f - Samples.width / 2f + (i + .5f) * step).roundToInt()
                assertEquals(tint.ink, image.getPixel(x, 48 - 9))
                assertEquals(tint.light, image.getPixel(x, 48 - 15))
            }
            image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
            for (picker in pickers) {
                val target = picker.outerButtons.single { it.key == theme.id }
                for (i in pixels.indices) {
                    if (Color.alpha(pixels[i]) < 128) continue
                    val local = Pt(i % image.width - 63.5f, i / image.width - 47.5f)
                    val point = target.at + local.rotate(target.angle)
                    assertEquals(theme.name, target, picker.hit(point))
                }
            }
        }
        image.recycle()
    }
}
