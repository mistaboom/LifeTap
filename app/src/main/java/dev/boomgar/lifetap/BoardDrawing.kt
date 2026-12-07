package dev.boomgar.lifetap

import android.graphics.*
import androidx.core.graphics.withSave
import dev.boomgar.lifetap.LifeTapTheme.Board as Style
import dev.boomgar.lifetap.LifeTapTheme.Dial
import dev.boomgar.lifetap.LifeTapTheme.Text as Type
import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.model.*
import kotlin.math.roundToInt

/** Shared canvas primitives and reusable paint objects for the table and its rings. */
internal abstract class BoardDrawing {
    protected val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    protected val line =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    protected val type =
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = Type.face
            textAlign = Paint.Align.CENTER
            isLinearText = true
        }
    protected val bounds = Rect()
    protected val path = Path()
    protected val dark = Style.dark
    protected val ivory = Style.ivory

    protected fun Canvas.crownLabel(caption: String, color: Int) {
        if (caption.isEmpty()) crown(color)
        else {
            at(Pt(-5f, 0f), scale = .77f) { crown(color) }
            label(caption, 9f, 1f, Type.partner, 12f, color)
        }
    }

    /** Bisect adjacent targets, matching the nearest-button rule used for touches. */
    protected fun Canvas.spokes(
        center: Pt,
        buttons: List<Target>,
        innerRadius: Float,
        outerRadius: Float,
        progress: Float,
    ) {
        val inset = Dial.separatorInset * progress
        if (outerRadius - innerRadius <= 2f * inset) return
        val separator =
            stroke(
                Dial.separatorWidth,
                faded(ivory, (progress * Dial.separatorOpacity).roundToInt()),
            )
        for (target in buttons) {
            val v = target.at - center
            val length = v.length()
            if (length == 0f) continue
            val ray = (v * (1f / length)).rotate(180f / buttons.size)
            val inner = ray * (innerRadius + inset)
            val outer = ray * (outerRadius - inset)
            drawLine(inner.x, inner.y, outer.x, outer.y, separator)
        }
    }

    protected fun Canvas.crown(color: Int) {
        poly(
            color,
            Style.iconStroke,
            -11f,
            -6f,
            -5f,
            -1f,
            0f,
            -9f,
            5f,
            -1f,
            11f,
            -6f,
            8f,
            6f,
            -8f,
            6f,
            -11f,
            -6f,
        )
        drawLine(-7f, 9.5f, 7f, 9.5f, stroke(Style.iconStroke, color))
        for (x in listOf(-11f, 0f, 11f)) drawCircle(
            x,
            if (x == 0f) -9f else -6f,
            1.6f,
            solid(color),
        )
    }

    protected fun Canvas.sign(plus: Boolean, r: Float, color: Int, width: Float) {
        drawLine(-r, 0f, r, 0f, stroke(width, color))
        if (plus) drawLine(0f, -r, 0f, r, line)
    }

    protected fun Canvas.poly(color: Int, width: Float, vararg points: Float) {
        path.rewind()
        path.moveTo(points[0], points[1])
        for (i in 2 until points.size step 2) path.lineTo(points[i], points[i + 1])
        drawPath(path, stroke(width, color))
    }

    protected fun Canvas.label(
        text: String,
        x: Float,
        y: Float,
        size: Float,
        limit: Float,
        color: Int,
        markOrientation: Boolean = false,
    ) {
        type.color = color
        type.textSize = size
        val measured = type.measureText(text)
        if (measured > limit) type.textSize = size * limit / measured
        type.getTextBounds(text, 0, text.length, bounds)
        drawText(text, x, y - bounds.exactCenterY(), type)
        if (markOrientation && needsOrientationMark(text)) {
            val weight = (type.textSize * Type.underlineWeight).coerceAtLeast(Type.minimumUnderline)
            val bottom = y + bounds.height() / 2f + type.textSize * Type.underlineGap + weight / 2f
            val half = bounds.width() / 2f
            drawLine(x - half, bottom, x + half, bottom, stroke(weight, color))
        }
    }

    protected fun solid(color: Int) = fill.apply { this.color = color }

    protected fun stroke(width: Float, color: Int) = line.apply {
        strokeWidth = width
        this.color = color
    }

    protected fun faded(color: Int, alpha: Int) = (color and 0xffffff) or (alpha shl 24)

    /** Fade a complete control as a unit, so its overlapping strokes stay opaque to one another. */
    protected inline fun Canvas.fading(opacity: Float, draw: Canvas.() -> Unit) {
        if (opacity <= 0f) return
        if (opacity >= 1f) return draw()
        val saved = saveLayerAlpha(null, (255f * opacity).roundToInt())
        draw()
        restoreToCount(saved)
    }

    protected inline fun Canvas.at(
        p: Pt,
        angle: Float = 0f,
        scale: Float = 1f,
        draw: Canvas.() -> Unit,
    ) {
        withSave {
            translate(p.x, p.y)
            rotate(angle)
            scale(scale, scale)
            draw()
        }
    }
}

/** Mark a numeric readout if someone across the table could read it in reverse. */
internal fun needsOrientationMark(text: String): Boolean {
    val first =
        when (text.firstOrNull()) {
            '+',
            '-',
            '−' -> 1
            else -> 0
        }
    // A trailing zero would become a leading zero. The table never prints padded values.
    if (first >= text.length || text.last() == '0') return false
    var ambiguous = false
    for (i in first until text.length) {
        val digit = text[i]
        if (digit !in "0125689") return false
        if (digit == '6' || digit == '9' || digit != text[text.lastIndex - i + first])
            ambiguous = true
    }
    return ambiguous
}
