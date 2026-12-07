package dev.boomgar.lifetap

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import androidx.core.graphics.PathParser
import dev.boomgar.lifetap.model.CounterCatalog
import dev.boomgar.lifetap.model.CounterSymbol

/** Original single-color silhouettes. Cutouts show the actual surface beneath each icon. */
internal object CounterIcons {
    private val ink =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = LifeTapTheme.Text.face
            textAlign = Paint.Align.CENTER
        }
    private val bounds = Rect()
    private val paths =
        CounterSymbol.entries.associateWith { symbol ->
            artwork(symbol)?.let { data ->
                PathParser.createPathFromPathData(data).apply {
                    fillType = Path.FillType.EVEN_ODD
                    offset(-12f, -12f)
                }
            }
        }

    /** Draw in a 24 dp square centered on the current origin. */
    fun draw(canvas: Canvas, key: String, color: Int) {
        val definition = CounterCatalog.resolve(key)
        ink.color = color
        val path = paths[definition.symbol]
        if (path != null) {
            canvas.drawPath(path, ink)
            return
        }
        // Saved custom counters retain their original two-character monogram.
        val text = definition.abbreviation
        ink.textSize = LifeTapTheme.Text.counterKey
        val width = ink.measureText(text)
        if (width > 23f) ink.textSize *= 23f / width
        ink.getTextBounds(text, 0, text.length, bounds)
        canvas.drawText(text, 0f, -bounds.exactCenterY(), ink)
    }

    // Keep path data in a standard 0..24 view box so each glyph can be edited independently.
    private fun artwork(symbol: CounterSymbol): String? =
        when (symbol) {
            CounterSymbol.POISON ->
                "M8 1H16V3.5H8Z M9 5H15V6Q21 7.8 21 13V19Q21 23 17 23H7Q3 23 3 19V13Q3 7.8 9 6Z " +
                    "M7 12.2C7 6.6 17 6.6 17 12.2Q17 14.8 14.4 15.4V16.35H9.6V15.4Q7 14.8 7 12.2Z " +
                    "M8.1 11.3L11.2 12Q11.2 14.5 9.1 13.8Q7.9 13.4 8.1 11.3Z " +
                    "M15.9 11.3L12.8 12Q12.8 14.5 14.9 13.8Q16.1 13.4 15.9 11.3Z " +
                    "M6.4 17.9L7 16.4L12 18.4L17 16.4L17.6 17.9L14.2 19.2L17.6 20.5L17 22L12 20L7 22L6.4 20.5L9.8 19.2Z"
            CounterSymbol.ENERGY -> "M14.8 1L3 14H10.3L8.5 23L21 9H13.4Z"
            CounterSymbol.EXPERIENCE ->
                "M4 9A8 8 0 1 1 20 9A8 8 0 1 1 4 9Z " +
                    "M12 3.4L13.6 7L17.6 7.4L14.6 10.1L15.4 14L12 12L8.6 14L9.4 10.1L6.4 7.4L10.4 7Z " +
                    "M5.4 15.8Q7.8 18.1 11.3 18.4L8.9 23.2L6.9 20.2L3.3 20.5Z " +
                    "M18.6 15.8Q16.2 18.1 12.7 18.4L15.1 23.2L17.1 20.2L20.7 20.5Z"
            CounterSymbol.RADIATION ->
                "M9.6 12A2.4 2.4 0 1 1 14.4 12A2.4 2.4 0 1 1 9.6 12Z " +
                    "M1 12Q1 5.65 6.5 2.47L10 8.54Q8 9.7 8 12Z " +
                    "M23 12Q23 5.65 17.5 2.47L14 8.54Q16 9.7 16 12Z " +
                    "M6.5 21.53Q12 24.7 17.5 21.53L14 15.46Q12 16.62 10 15.46Z"
            CounterSymbol.TICKETS ->
                "M2.5 4.5H21.5Q23 4.5 23 6V9.2C19.4 9.2 19.4 14.8 23 14.8V18Q23 19.5 21.5 19.5H2.5Q1 19.5 1 18V14.8C4.6 14.8 4.6 9.2 1 9.2V6Q1 4.5 2.5 4.5Z " +
                    "M15 6H16.8V8.6H15Z M15 10.7H16.8V13.3H15Z M15 15.4H16.8V18H15Z " +
                    "M6 9H12.6V10.8H6Z M6 13H10.7V14.8H6Z"
            CounterSymbol.ACORNS ->
                "M2.5 10Q2.9 4.6 10.8 4Q11.3 1.3 15.1 0.6L15.9 2.5Q13.7 2.8 13.3 4Q21 4.7 21.5 10Z " +
                    "M4.2 11.7H19.8Q19.7 19.3 13.7 21.2L12 23.2L10.3 21.2Q4.3 19.3 4.2 11.7Z " +
                    "M6.7 13.4H8.5Q8.6 15.8 10.2 17.2L9 18.5Q6.8 16.7 6.7 13.4Z"
            CounterSymbol.SPEED ->
                "M4.4 20A11 11 0 1 1 19.6 20H16.2A8.4 8.4 0 1 0 7.8 20Z " +
                    "M10.4 13.9L17.4 7.3L13.9 16.2A2.2 2.2 0 1 1 10.4 13.9Z " +
                    "M11 6H13V8.9H11Z M5.6 10L7 8.6L8.9 10.6L7.5 12Z M5 13.6H7.9V15.6H5Z M16.1 13.6H19V15.6H16.1Z"
            CounterSymbol.RING ->
                "M3.3 12C6.8 6 14.2 3.3 18.5 5.9C22.8 8.5 21.3 15.7 15.1 20C9.2 24.1 2.6 22.6 1.7 18.2Q1 15.9 3.3 12Z " +
                    "M5.1 12.7C8.1 8.1 14.8 5.9 16.6 7.9C18.3 9.9 14.4 14.4 10.9 16.4C6 19.1 2.4 17.4 5.1 12.7Z " +
                    "M20.5 0.1L21.35 2.35L23.7 3.2L21.35 4.05L20.5 6.3L19.65 4.05L17.3 3.2L19.65 2.35Z"
            CounterSymbol.STORM ->
                "M6 15H5.5C-0.5 15 -0.3 6.1 5.4 6.2C7.2 -0.3 17 -0.2 18.3 6.6C24.7 6.7 24.3 15 18.5 15H17.1L18.9 12.6H14.2L16.2 8H10.2Z " +
                    "M11.3 9.7H13.7L11.7 14.3H15.6L8.9 23.1L10.5 16.9H7Z"
            CounterSymbol.FLAME ->
                "M12 1C12.5 5.3 5.8 7.7 6.4 13.2Q4.6 11.9 4.6 9.8C-1 20.4 8.1 23 12 23C20.4 23 24.2 13 18.1 7.5Q18.2 10 16.8 11.4Q17.2 5.3 12 1Z " +
                    "M12.6 12C12.5 14.8 8.9 15.6 9 18.3C9.2 22.1 15.1 22 15.3 18.2Q15.5 15.5 12.6 12Z"
            CounterSymbol.SHIELD ->
                "M12 1L21.4 4.4V11.3Q21.4 18.1 12 23Q2.6 18.1 2.6 11.3V4.4Z M12 4V19.9Q18.8 15.9 18.8 11.3V6.3Z"
            CounterSymbol.HEART ->
                "M12 22L3.6 13.7C-3.5 6.4 6.3 -2 12 5.7C17.7 -2 27.5 6.4 20.4 13.7Z"
            CounterSymbol.TEXT -> null
        }
}
