package dev.boomgar.lifetap

import android.graphics.*
import androidx.core.graphics.withClip
import androidx.core.graphics.withSave
import dev.boomgar.lifetap.LifeTapTheme.Board as Style
import dev.boomgar.lifetap.LifeTapTheme.Pill
import dev.boomgar.lifetap.LifeTapTheme.Text as Type
import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.model.*
import kotlin.math.abs
import kotlin.math.min

/** Draws in the same dp coordinate space used for hit testing in [TableLayout]. */
internal class TablePainter {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    private val type =
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = Type.face
            textAlign = Paint.Align.CENTER
            isLinearText = true
        }
    private val bounds = Rect()
    private val path = Path()
    private val dark = Style.dark
    private val ivory = Style.ivory

    fun draw(
        canvas: Canvas,
        layout: TableLayout,
        drag: Pt?,
        commanderId: Int?,
        deltas: Map<Int, Int>,
    ) {
        val board = layout.board
        val players = layout.game.players
        val owner = commanderId?.let { id ->
            players.find { p -> p.commanders.any { it.id == id } }
        }
        val commander = owner?.commanders?.find { it.id == commanderId }
        val highlighted =
            if (drag != null && commander != null) layout.dropRecipient(drag) else null

        canvas.drawColor(dark)
        layout.seats.forEachIndexed { i, seat ->
            val p = players[i]
            val sector = board.sectors[i]
            val tint = p.tint
            path.rewind()
            path.moveTo(board.center.x, board.center.y)
            for (point in sector.polygon) path.lineTo(point.x, point.y)
            path.close()
            val reach = sector.polygon.maxOf { (it - sector.center).length() }
            fill.color = Color.WHITE
            fill.shader =
                RadialGradient(
                    sector.center.x,
                    sector.center.y,
                    reach * Style.gradientReach,
                    tint.light,
                    tint.dark,
                    Shader.TileMode.CLAMP,
                )
            canvas.drawPath(path, fill)
            fill.shader = null
            canvas.withClip(path) {
                if (p.id == highlighted) {
                    canvas.drawColor(Style.highlight)
                    canvas.drawPath(path, stroke(Style.highlightStroke, tint.ink))
                }
                val value = if (commander == null) p.life else commander.damage[p.id] ?: 0
                canvas.at(seat.number, seat.rotation) {
                    val scale = seat.size / TableMetrics.scoreSize
                    if (commander == null) scoreSurface(seat, scale)
                    label(
                        value.toString().replace('-', '−'),
                        0f,
                        0f,
                        seat.size,
                        Type.scoreWidth * scale,
                        tint.ink,
                    )
                }
                if (commander != null) {
                    canvas.at(seat.number, seat.rotation, seat.size / TableMetrics.scoreSize) {
                        translate(0f, -TableMetrics.signOffset)
                        crown(tint.ink)
                        translate(0f, 2f * TableMetrics.signOffset)
                        label("of 21", 0f, 0f, Type.commandLimit, 90f, tint.ink)
                    }
                } else {
                    canvas.controls(seat, p, layout.game.playing, deltas[p.id] ?: 0)
                }
            }
        }
        board.ends.forEachIndexed { index, end ->
            canvas.drawLine(
                board.center.x,
                board.center.y,
                end.x,
                end.y,
                stroke(Style.dividerStroke, dark),
            )
            if (!layout.game.playing) {
                canvas.divider(board.center, end, layout.dividers.filter { it.ray == index })
            }
        }
        canvas.hub(layout.hub, layout.game.playing)
        if (owner != null && drag != null) {
            canvas.at(drag) {
                drawCircle(0f, 0f, Style.ghostRadius, solid(dark))
                drawCircle(0f, 0f, Style.ghostRadius - 1f, stroke(Style.iconStroke, owner.tint.ink))
                scale(Style.ghostScale, Style.ghostScale)
                crown(owner.tint.ink)
            }
        }
    }

    /** Draw one surface per group so the translucent fill never doubles at a button seam. */
    private fun Canvas.pill(halfWidth: Float, halfHeight: Float) {
        val corner = min(halfWidth, halfHeight) * Pill.roundness
        drawRoundRect(
            -halfWidth,
            -halfHeight,
            halfWidth,
            halfHeight,
            corner,
            corner,
            solid(Pill.fill),
        )
    }

    /** The placement engine reserves this entire rectangle, including clearance for rotation. */
    private fun Canvas.scoreSurface(seat: SeatLayout, scale: Float) {
        val up = seat.controls.firstOrNull { it.action == Action.PRESET_UP } ?: return
        val down = seat.controls.firstOrNull { it.action == Action.PRESET_DOWN } ?: return
        val halfWidth = TableMetrics.scoreHalfWidth * scale
        val top = (up.at - seat.number).rotate(-seat.rotation).y - up.radius + Pill.inset
        val bottom = (down.at - seat.number).rotate(-seat.rotation).y + down.radius - Pill.inset
        at(Pt(0f, (top + bottom) / 2f)) { pill(halfWidth, (bottom - top) / 2f) }
    }

    private fun Canvas.controls(seat: SeatLayout, player: Player, playing: Boolean, delta: Int) {
        val ink = player.tint.ink
        if (!playing) {
            val crown = seat.controls.firstOrNull { it.action == Action.COMMANDERS }
            if (crown != null) {
                val a = seat.controls.firstOrNull { it.action == Action.LESS } ?: crown
                val b = seat.controls.firstOrNull { it.action == Action.MORE } ?: crown
                val span = b.at - a.at
                val radius = crown.radius * Pill.radius / TableMetrics.controlRadius
                at((a.at + b.at) * .5f, span.angle()) { pill(span.length() / 2f + radius, radius) }
            }
        }
        for (t in seat.controls) {
            if (t.action == Action.NUMBER) continue
            at(t.at, t.angle, t.radius / TableMetrics.controlRadius) {
                when (t.action) {
                    Action.UP,
                    Action.DOWN -> {
                        val up = t.action == Action.UP
                        // Replace just the active sign with its running change.
                        if (delta != 0 && up == (delta > 0)) {
                            val text = (if (up) "+" else "−") + abs(delta.toLong())
                            label(text, 0f, 0f, Type.delta, 94f, ink)
                        } else
                            sign(
                                up,
                                Style.lifeSignRadius,
                                faded(ink, Style.signOpacity),
                                Style.lifeSignStroke,
                            )
                    }
                    Action.PRESET_UP,
                    Action.PRESET_DOWN ->
                        sign(
                            t.action == Action.PRESET_UP,
                            Style.lifeSignRadius,
                            ink,
                            Style.lifeSignStroke,
                        )
                    Action.ROTATE -> rotateIcon(faded(ink, Style.rotationOpacity))
                    Action.MORE,
                    Action.LESS ->
                        sign(
                            t.action == Action.MORE,
                            Style.commanderSignRadius,
                            ink,
                            Style.iconStroke,
                        )
                    Action.CROWN,
                    Action.COMMANDERS -> {
                        if (playing) pill(Pill.radius, Pill.radius)
                        val color =
                            if (player.commanders.isEmpty()) faded(ink, Style.disabledCrownOpacity)
                            else ink
                        if (t.caption.isEmpty()) crown(color)
                        else if (t.caption == "+") label("+", 0f, 0f, Type.more, 28f, color)
                        else {
                            at(Pt(-5f, 0f), scale = .77f) { crown(color) }
                            label(t.caption, 9f, 1f, Type.partner, 12f, color)
                        }
                    }
                    Action.COUNTERS -> counter(player, ink)
                    else -> Unit
                }
            }
        }
    }

    private fun Canvas.counter(player: Player, ink: Int) {
        val key = player.visibleCounter
        if (key == null) {
            pill(Pill.radius, Pill.radius)
            poly(ink, 1.8f, 0f, -10f, 11f, -4.6f, 0f, 1f, -11f, -4.6f, 0f, -10f)
            for (y in listOf(0f, 4.7f)) poly(ink, 1.8f, -11f, y, 0f, y + 5.5f, 11f, y)
            return
        }
        pill(TableMetrics.counterWidth / 2f - 2f * Pill.inset, Pill.radius)
        at(Pt(-16f, 0f)) {
            val definition = CounterCatalog.resolve(key)
            when (definition.symbol) {
                CounterSymbol.POISON -> {
                    poly(ink, 1.8f, -4.5f, -10f, 4.5f, -10f)
                    poly(
                        ink,
                        1.8f,
                        -3f,
                        -10f,
                        -3f,
                        -3f,
                        -9f,
                        8f,
                        -8f,
                        9f,
                        8f,
                        9f,
                        9f,
                        8f,
                        3f,
                        -3f,
                        3f,
                        -10f,
                    )
                    drawLine(-5f, 1f, 5f, 1f, stroke(1.8f, ink))
                }
                CounterSymbol.ENERGY ->
                    poly(
                        ink,
                        2f,
                        2f,
                        -11f,
                        -8f,
                        2f,
                        0f,
                        2f,
                        -2f,
                        11f,
                        8f,
                        -2f,
                        0f,
                        -2f,
                        2f,
                        -11f,
                    )
                CounterSymbol.RADIATION -> {
                    drawCircle(0f, 0f, 2.3f, solid(ink))
                    val ring = stroke(5.2f, ink)
                    ring.strokeCap = Paint.Cap.BUTT
                    repeat(3) { drawArc(-7f, -7f, 7f, 7f, 60f + it * 120, 60f, false, ring) }
                    ring.strokeCap = Paint.Cap.ROUND
                }
                CounterSymbol.TEXT ->
                    label(definition.abbreviation, 0f, 0f, Type.counterKey, 23f, ink)
            }
        }
        label(player.counters.getValue(key).toString(), 12f, 0f, Type.counterValue, 32f, ink)
    }

    private fun Canvas.divider(center: Pt, end: Pt, buttons: List<Target>) {
        if (buttons.isEmpty()) return
        val a = buttons.first().at
        val b = buttons.last().at
        val axis = end - center
        val outward = axis * (1f / axis.length())
        // The grip is on the draggable line, outside either tap target.
        val radius = buttons.first().radius
        val inside = radius - Style.dividerBorder
        val innerGap = (a - center).length() - TableMetrics.setupHubRadius
        val outerGap = (end - b).length()
        val grip =
            if (innerGap >= outerGap) a - outward * min(Style.gripOffset, (innerGap + inside) * .5f)
            else b + outward * min(Style.gripOffset, (outerGap + inside) * .5f)
        at(grip, axis.angle()) {
            val r = Style.gripRadius
            drawRoundRect(-Style.gripHalfLength, -r, Style.gripHalfLength, r, r, r, solid(dark))
            for (x in listOf(-5f, 0f, 5f)) drawCircle(x, 0f, 1.25f, solid(Style.gripDots))
        }
        if (a == b) {
            drawCircle(a.x, a.y, radius, solid(Style.dividerOutline))
            drawCircle(a.x, a.y, inside, solid(dark))
        } else {
            drawLine(a.x, a.y, b.x, b.y, stroke(2f * radius, Style.dividerOutline))
            drawLine(a.x, a.y, b.x, b.y, stroke(2f * inside, dark))
            at((a + b) * .5f, axis.angle()) {
                drawLine(0f, -7f, 0f, 7f, stroke(Style.dividerBorder, Style.dividerSeparator))
            }
        }
        buttons.forEach { t ->
            at(t.at) {
                sign(t.action == Action.ADD, Style.dividerSignRadius, ivory, Style.iconStroke)
            }
        }
    }

    private fun Canvas.hub(target: Target, playing: Boolean) =
        at(target.at) {
            val r = target.radius
            drawCircle(
                0f,
                0f,
                r + if (playing) Style.menuOutlineWidth else Style.startOutlineWidth,
                solid(if (playing) Style.menuOutline else dark),
            )
            drawCircle(0f, 0f, r, solid(if (playing) dark else ivory))
            if (playing) {
                for (x in listOf(-9f, 0f, 9f)) drawCircle(x, 0f, 2.35f, solid(ivory))
            } else {
                path.rewind()
                path.moveTo(-6f, -20f)
                path.lineTo(10f, -10f)
                path.lineTo(-6f, 0f)
                path.close()
                drawPath(path, solid(dark))
                drawPath(path, stroke(1.6f, dark))
                label("Start", 0f, 13f, Type.start, 55f, dark)
            }
        }

    private fun Canvas.crown(color: Int) {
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

    private fun Canvas.rotateIcon(color: Int) {
        drawArc(-9f, -9f, 9f, 9f, 8f, 322f, false, stroke(2f, color))
        poly(color, 2f, 1f, -4.5f, 7.8f, -4.5f, 7.8f, -11.3f)
    }

    private fun Canvas.sign(plus: Boolean, r: Float, color: Int, width: Float) {
        drawLine(-r, 0f, r, 0f, stroke(width, color))
        if (plus) drawLine(0f, -r, 0f, r, line)
    }

    private fun Canvas.poly(color: Int, width: Float, vararg points: Float) {
        path.rewind()
        path.moveTo(points[0], points[1])
        for (i in 2 until points.size step 2) path.lineTo(points[i], points[i + 1])
        drawPath(path, stroke(width, color))
    }

    private fun Canvas.label(
        text: String,
        x: Float,
        y: Float,
        size: Float,
        limit: Float,
        color: Int,
    ) {
        type.color = color
        type.textSize = size
        val measured = type.measureText(text)
        if (measured > limit) type.textSize = size * limit / measured
        type.getTextBounds(text, 0, text.length, bounds)
        drawText(text, x, y - bounds.exactCenterY(), type)
    }

    private fun solid(color: Int) = fill.apply { this.color = color }

    private fun stroke(width: Float, color: Int) = line.apply {
        strokeWidth = width
        this.color = color
    }

    private fun faded(color: Int, alpha: Int) = (color and 0xffffff) or (alpha shl 24)

    private inline fun Canvas.at(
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
