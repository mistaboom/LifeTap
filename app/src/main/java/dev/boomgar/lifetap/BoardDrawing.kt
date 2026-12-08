package dev.boomgar.lifetap

import android.graphics.*
import androidx.core.graphics.withSave
import dev.boomgar.lifetap.LifeTapTheme.Board as Style
import dev.boomgar.lifetap.LifeTapTheme.Dial
import dev.boomgar.lifetap.LifeTapTheme.Pill
import dev.boomgar.lifetap.LifeTapTheme.Samples
import dev.boomgar.lifetap.LifeTapTheme.Text as Type
import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.geometry.direction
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

    // Always draw structural lines in board coordinates, before scaling any artwork.
    protected fun dividerPen() = stroke(Style.dividerStroke, theme.divider)

    protected fun separatorPen(opacity: Float = 1f) =
        stroke(Style.separatorWidth, theme.separator(opacity))

    protected fun Canvas.toolDisk(surface: Int = theme.pill) {
        drawCircle(0f, 0f, Pill.radius, solid(surface))
    }

    /** One surface for every menu. The hub stays fixed while each band reveals its icons. */
    protected fun Canvas.drawRings(layout: TableLayout, icon: Canvas.(Target) -> Unit) {
        at(layout.hub.at) {
            drawCircle(0f, 0f, layout.outerRadius, solid(theme.ring))
            if (!layout.game.playing && layout.outer == Action.THEMES) previewSeats(layout)
            else drawCircle(0f, 0f, layout.hub.radius, solid(theme.base))
            for (ring in layout.rings) {
                if (ring.scale <= 0f) continue
                separators(
                    ring.inner,
                    ring.outer,
                    ring.buttons.size,
                    (ring.scale / layout.dialScale).coerceIn(0f, 1f),
                    ring::separatorDirection,
                )
            }
            drawCircle(0f, 0f, layout.outerRadius, dividerPen())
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

    private inline fun Canvas.separators(
        inner: Float,
        outer: Float,
        count: Int,
        opacity: Float,
        directionAt: (Int) -> Pt,
    ) {
        val pen = separatorPen(opacity)
        drawCircle(0f, 0f, inner, pen)
        val inset = Dial.separatorInset * (outer - inner) / TableMetrics.ringWidth
        for (i in 0 until count) {
            val ray = directionAt(i)
            val from = ray * (inner + inset)
            val to = ray * (outer - inset)
            drawLine(from.x, from.y, to.x, to.y, pen)
        }
    }

    /** Setup uses the spare inner band to preview all seats in joining order. */
    private fun Canvas.previewSeats(layout: TableLayout) {
        val r = layout.menuRadius
        val sweep = 360f / theme.palette.size
        val radius = (layout.hub.radius + r) / 2f
        theme.palette.forEachIndexed { i, tint ->
            val angle = i * sweep - 90f
            drawArc(-r, -r, r, r, angle - sweep / 2f, sweep, true, solid(tint.light))
            at(direction(angle) * radius, angle + 270f, layout.dialScale * layout.outerProgress) {
                label(
                    layout.game.startingLife.toString(),
                    0f,
                    0f,
                    Samples.previewSize,
                    48f,
                    tint.ink,
                    glow = theme.glow,
                )
            }
        }
        drawCircle(0f, 0f, layout.hub.radius, solid(theme.base))
        separators(layout.hub.radius, r, theme.palette.size, layout.outerProgress) { i ->
            direction((i + .5f) * sweep - 90f)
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
        glow: LifeTapTheme.Glow? = null,
    ) {
        type.color = color
        type.textSize = size
        val measured = type.measureText(text)
        if (measured > limit) type.textSize = size * limit / measured
        type.getTextBounds(text, 0, text.length, bounds)
        if (glow != null)
            type.setShadowLayer(
                type.textSize * glow.radius,
                0f,
                0f,
                faded(color, glow.opacity),
            )
        drawText(text, x, y - bounds.exactCenterY(), type)
        if (glow != null) type.clearShadowLayer()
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
