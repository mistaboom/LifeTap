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
internal abstract class BoardDrawing(val theme: TableTheme) {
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

    /**
     * The same letter travels from a Blackout crown to each recipient's damage flag. Inverting the
     * second partner still distinguishes the two commanders at one seat.
     */
    protected fun Canvas.commanderSymbol(
        source: CommanderDisplay,
        color: Int,
        caption: String = "",
    ) {
        if (!theme.monochrome) return crownLabel(caption, color)
        at(Pt(0f, -8f), scale = .63f) { crown(color) }
        label(theme.tint(source.owner).label, 0f, 6f, Type.seatLetter, 19f, color)
    }

    protected fun Canvas.crownLabel(caption: String, color: Int) {
        if (caption.isEmpty()) crown(color)
        else {
            at(Pt(-5f, 0f), scale = .77f) { crown(color) }
            label(caption, 9f, 1f, Type.partner, 12f, color)
        }
    }

    /** One surface for every menu. The hub stays fixed while each band reveals its icons. */
    protected fun Canvas.drawRings(layout: TableLayout, icon: Canvas.(Target) -> Unit) {
        val center = layout.hub.at
        val scale = layout.dialScale
        at(center) {
            drawCircle(
                0f,
                0f,
                layout.outerRadius + Style.menuOutlineWidth * scale,
                solid(theme.menuOutline),
            )
            drawCircle(0f, 0f, layout.outerRadius, solid(theme.ring))
            drawCircle(0f, 0f, layout.hub.radius, solid(theme.base))
            for (ring in layout.rings) {
                if (ring.scale <= 0f) continue
                val opacity = (ring.scale / scale).coerceIn(0f, 1f)
                val separator =
                    stroke(
                        Dial.separatorWidth * scale,
                        faded(theme.ink, (opacity * Dial.separatorOpacity).roundToInt()),
                    )
                drawCircle(0f, 0f, ring.inner, separator)
                val inset = Dial.separatorInset * ring.scale
                for (button in ring.buttons) {
                    // The painted spoke is the same bisector used for touch dispatch.
                    val ray = (button.at - center).rotate(180f / ring.buttons.size)
                    val length = ray.length()
                    if (length == 0f) continue
                    val from = ray * ((ring.inner + inset) / length)
                    val to = ray * ((ring.outer - inset) / length)
                    drawLine(from.x, from.y, to.x, to.y, separator)
                }
            }
        }
        for (ring in layout.rings) {
            if (ring.scale <= 0f) continue
            for (t in ring.buttons) at(t.at, t.angle, ring.scale) {
                when (t.action) {
                    Action.CONFIRM,
                    Action.CONFIRM_DISABLE,
                    Action.EDIT_LAYOUT,
                    Action.COUNTER_SAVE -> {
                        val color =
                            if (layout.interactive(t)) theme.confirmInk
                            else faded(theme.confirmInk, Dial.inactiveOpacity)
                        poly(color, Dial.actionStroke, -12f, 0f, -4f, 8f, 12f, -9f)
                    }
                    Action.CANCEL,
                    Action.COUNTER_CANCEL -> closeMark(theme.cancelInk)
                    else -> icon(t)
                }
            }
        }
    }

    protected fun Canvas.closeMark(color: Int) =
        at(Pt(0f, 0f), 45f) {
            sign(true, Dial.symbolRadius, color, Dial.actionStroke)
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
        glow: Boolean = false,
    ) {
        type.color = color
        type.textSize = size
        val measured = type.measureText(text)
        if (measured > limit) type.textSize = size * limit / measured
        type.getTextBounds(text, 0, text.length, bounds)
        if (glow)
            type.setShadowLayer(
                type.textSize * Type.glowRadius,
                0f,
                0f,
                faded(color, Type.glowOpacity),
            )
        drawText(text, x, y - bounds.exactCenterY(), type)
        if (glow) type.clearShadowLayer()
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
