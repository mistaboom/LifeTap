package dev.boomgar.lifetap

import android.graphics.Canvas
import android.graphics.Path
import androidx.core.graphics.withSave
import dev.boomgar.lifetap.LifeTapTheme.Board
import dev.boomgar.lifetap.LifeTapTheme.Samples

internal class ThemePainter(theme: TableTheme) : BoardDrawing(theme) {
    /** Flat brush, with a ferrule and split bristles to distinguish it from the pencil. */
    fun brush(canvas: Canvas, color: Int) = canvas.withSave {
        rotate(38f)
        path.rewind()
        path.moveTo(-8f, 11f)
        path.lineTo(-8f, -2f)
        path.quadTo(-8f, -4f, -6f, -4f)
        path.lineTo(-2.4f, -4f)
        path.lineTo(-2.4f, -11f)
        path.cubicTo(-2.4f, -14f, 2.4f, -14f, 2.4f, -11f)
        path.lineTo(2.4f, -4f)
        path.lineTo(6f, -4f)
        path.quadTo(8f, -4f, 8f, -2f)
        path.lineTo(8f, 11f)
        path.close()
        val pen = stroke(Board.iconStroke, color)
        drawPath(path, pen)
        drawLine(-8f, 1f, 8f, 1f, pen)
        drawLine(-3f, 11f, -3f, 7f, pen)
        drawLine(2f, 11f, 2f, 5f, pen)
    }

    /** Each chip shows the seat background and its actual number color, in joining order. */
    fun sample(canvas: Canvas, sample: TableTheme) =
        with(canvas) {
            val selected = sample == theme
            val half = Samples.width / 2f
            val step = Samples.width / sample.palette.size
            val top = -19f
            val bottom = top + Samples.height
            val r = Samples.corner
            path.rewind()
            path.addRoundRect(-half, top, half, bottom, r, r, Path.Direction.CW)
            withSave {
                clipPath(path)
                sample.palette.forEachIndexed { i, tint ->
                    val left = -half + i * step
                    drawRect(left, top, left + step + 1f, bottom, solid(tint.light))
                    drawCircle(left + step / 2f, (top + bottom) / 2f, Samples.dot, solid(tint.ink))
                }
            }
            drawPath(path, separatorPen())
            if (selected) {
                val gap = 2.5f
                drawRoundRect(
                    -half - gap,
                    top - gap,
                    half + gap,
                    bottom + gap,
                    r + gap,
                    r + gap,
                    stroke(Board.iconStroke, theme.accent),
                )
            }
            val y = 14f
            if (selected) {
                type.textSize = Samples.nameSize
                val x = -type.measureText(sample.name) / 2f - 8f
                poly(theme.accent, Board.iconStroke, x - 5f, y, x - 1f, y + 3.5f, x + 5f, y - 4f)
            }
            label(
                sample.name,
                if (selected) 8f else 0f,
                y,
                Samples.nameSize,
                Samples.width - 16f,
                theme.ink,
            )
        }
}
