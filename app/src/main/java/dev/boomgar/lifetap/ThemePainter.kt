package dev.boomgar.lifetap

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.withSave
import dev.boomgar.lifetap.LifeTapTheme.Dial
import dev.boomgar.lifetap.LifeTapTheme.Samples
import dev.boomgar.lifetap.geometry.Pt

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
        val pen = stroke(Dial.iconStroke, color)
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
            drawPath(path, stroke(1f, theme.menuOutline))
            if (selected) {
                val gap = 2.5f
                drawRoundRect(
                    -half - gap,
                    top - gap,
                    half + gap,
                    bottom + gap,
                    r + gap,
                    r + gap,
                    stroke(Samples.selectionWidth, theme.ink),
                )
            }
            val y = 14f
            if (selected) {
                type.textSize = Samples.nameSize
                val x = -type.measureText(sample.name) / 2f - 8f
                poly(theme.ink, 1.9f, x - 5f, y, x - 1f, y + 3.5f, x + 5f, y - 4f)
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

    /** During setup the inner ring is free to show all six seats, even at a two-player table. */
    fun previewSeats(canvas: Canvas, life: Int, progress: Float) =
        with(canvas) {
            if (progress <= 0f) return@with
            val width = TableMetrics.ringWidth * progress
            val radius = TableMetrics.hubRadius + width / 2f
            val sweep = 360f / theme.palette.size
            theme.palette.forEachIndexed { i, tint ->
                val angle = i * sweep
                val pen = stroke(width * .94f, tint.light)
                pen.strokeCap = Paint.Cap.BUTT
                drawArc(
                    -radius,
                    -radius,
                    radius,
                    radius,
                    angle - 90f - sweep / 2f + 1f,
                    sweep - 2f,
                    false,
                    pen,
                )
                pen.strokeCap = Paint.Cap.ROUND
                at(Pt(0f, -radius).rotate(angle), angle + 180f, progress) {
                    label(life.toString(), 0f, 0f, 24f, 48f, tint.ink)
                }
            }
        }
}
