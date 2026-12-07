package dev.boomgar.lifetap

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import dev.boomgar.lifetap.model.CounterCatalog
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CounterIconsTest {
    @Test
    fun eachSymbolFitsItsBoxAndPreservesTheSurfaceUnderItsCutouts() {
        val images = mutableSetOf<List<Int>>()
        for (key in CounterCatalog.builtIns.map { it.key } + "Legacy") {
            val image = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(image)
            canvas.drawColor(Color.BLUE)
            canvas.translate(16f, 16f)
            CounterIcons.draw(canvas, key, Color.WHITE)
            val pixels = IntArray(32 * 32)
            image.getPixels(pixels, 0, 32, 0, 0, 32, 32)
            image.recycle()
            assertTrue("Blank icon for $key", Color.WHITE in pixels)
            assertTrue("Duplicate icon for $key", images.add(pixels.toList()))
            for ((i, pixel) in pixels.withIndex()) {
                // White over opaque blue must leave blue fully saturated, even at the edges.
                assertEquals(key, 255, Color.alpha(pixel))
                assertTrue(key, Color.blue(pixel) >= 254)
                if (i % 32 !in 4..27 || i / 32 !in 4..27) assertEquals(key, Color.BLUE, pixel)
            }
            if (key == "Poison") {
                // The forehead of the skull is a cutout in the body of the vial.
                assertEquals(Color.BLUE, pixels[14 * 32 + 16])
            }
        }
    }
}
