package dev.boomgar.lifetap

import android.graphics.*
import androidx.core.graphics.withClip
import androidx.core.graphics.withSave
import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.model.Player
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
            typeface = Typeface.create(Typeface.DEFAULT, 600, false)
            textAlign = Paint.Align.CENTER
            isLinearText = true
        }
    private val bounds = Rect()
    private val path = Path()
    private val dark = 0xff15181d.toInt()
    private val ivory = 0xfff7f5ee.toInt()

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
            if (
                drag != null &&
                    commander != null &&
                    drag.x in 0f..board.width &&
                    drag.y in 0f..board.height &&
                    (drag - board.center).length() > layout.hub.radius
            )
                board.hit(drag)
            else -1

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
                    reach * 1.24f,
                    tint.light,
                    tint.dark,
                    Shader.TileMode.CLAMP,
                )
            canvas.drawPath(path, fill)
            fill.shader = null
            canvas.withClip(path) {
                if (i == highlighted) {
                    canvas.drawColor(0x29ffffff)
                    canvas.drawPath(path, stroke(8f, tint.ink))
                }
                val value = if (commander == null) p.life else commander.damage[p.id] ?: 0
                canvas.at(seat.number, seat.rotation) {
                    label(
                        value.toString().replace('-', '−'),
                        0f,
                        0f,
                        seat.size,
                        seat.size * 1.32f,
                        tint.ink,
                    )
                }
                if (commander != null) {
                    canvas.at(seat.number, seat.rotation, seat.size / 104f) {
                        translate(0f, -65f)
                        crown(tint.ink)
                        translate(0f, 130f)
                        label("of 21", 0f, 0f, 17f, 90f, tint.ink)
                    }
                } else {
                    canvas.controls(seat, p, layout.game.playing, deltas[p.id] ?: 0)
                }
            }
        }
        board.ends.forEachIndexed { index, end ->
            canvas.drawLine(board.center.x, board.center.y, end.x, end.y, stroke(2.5f, dark))
            if (!layout.game.playing) {
                canvas.divider(board.center, end, layout.dividers.filter { it.extra == index })
            }
        }
        canvas.hub(layout.hub, layout.game.playing)
        if (owner != null && drag != null) {
            canvas.at(drag) {
                drawCircle(0f, 0f, 27f, solid(dark))
                drawCircle(0f, 0f, 26f, stroke(2f, owner.tint.ink))
                scale(1.25f, 1.25f)
                crown(owner.tint.ink)
            }
        }
    }

    private fun Canvas.controls(seat: SeatLayout, player: Player, playing: Boolean, delta: Int) {
        val ink = player.tint.ink
        if (!playing) {
            // The crown and its step buttons share one continuous pill.
            val group =
                seat.controls.filter {
                    it.action in listOf(Action.LESS, Action.COMMANDERS, Action.MORE)
                }
            if (group.isNotEmpty()) {
                val a = group.first()
                val b = group.last()
                drawLine(a.at.x, a.at.y, b.at.x, b.at.y, stroke(1.9f * a.radius, 0x1affffff))
            }
        }
        for (t in seat.controls) {
            if (t.action == Action.NUMBER) continue
            at(t.at, t.angle, t.radius / 21f) {
                when (t.action) {
                    Action.UP,
                    Action.DOWN -> {
                        val up = t.action == Action.UP
                        // Replace just the active sign with its running change.
                        if (delta != 0 && up == (delta > 0)) {
                            val text = (if (up) "+" else "−") + abs(delta.toLong())
                            label(text, 0f, 0f, 23f, 94f, ink)
                        } else sign(up, 10f, faded(ink, 188), 2.6f)
                    }
                    Action.ROTATE -> rotateIcon(faded(ink, 205))
                    Action.MORE,
                    Action.LESS -> sign(t.action == Action.MORE, 6.4f, ink, 1.9f)
                    Action.CROWN,
                    Action.COMMANDERS -> {
                        if (playing) drawCircle(0f, 0f, 20f, solid(0x1affffff))
                        val color = if (player.commanders.isEmpty()) faded(ink, 130) else ink
                        if (t.caption.isEmpty()) crown(color)
                        else if (t.caption == "+") label("+", 0f, 0f, 24f, 28f, color)
                        else {
                            at(Pt(-5f, 0f), scale = .77f) { crown(color) }
                            label(t.caption, 9f, 1f, 14f, 12f, color)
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
            drawCircle(0f, 0f, 20f, solid(0x1affffff))
            poly(ink, 1.8f, 0f, -10f, 11f, -4.6f, 0f, 1f, -11f, -4.6f, 0f, -10f)
            for (y in listOf(0f, 4.7f)) poly(ink, 1.8f, -11f, y, 0f, y + 5.5f, 11f, y)
            return
        }
        drawRoundRect(-34f, -20f, 34f, 20f, 20f, 20f, solid(0x20ffffff))
        at(Pt(-16f, 0f)) {
            when (key) {
                "Poison" -> {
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
                "Energy" ->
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
                "Radiation" -> {
                    drawCircle(0f, 0f, 2.3f, solid(ink))
                    val ring = stroke(5.2f, ink)
                    ring.strokeCap = Paint.Cap.BUTT
                    repeat(3) { drawArc(-7f, -7f, 7f, 7f, 60f + it * 120, 60f, false, ring) }
                    ring.strokeCap = Paint.Cap.ROUND
                }
                "Experience" -> label("XP", 0f, 0f, 15f, 23f, ink)
                else -> label(key.take(2), 0f, 0f, 15f, 23f, ink)
            }
        }
        label(player.counters.getValue(key).toString(), 12f, 0f, 20f, 32f, ink)
    }

    private fun Canvas.divider(center: Pt, end: Pt, buttons: List<Target>) {
        if (buttons.isEmpty()) return
        val a = buttons.first().at
        val b = buttons.last().at
        val axis = end - center
        val outward = axis * (1f / axis.length())
        // The grip is on the draggable line, outside either tap target.
        val innerGap = (a - center).length() - 40f
        val outerGap = (end - b).length()
        val grip =
            if (innerGap >= outerGap) a - outward * min(48f, (innerGap + 20f) * .5f)
            else b + outward * min(48f, (outerGap + 20f) * .5f)
        at(grip, axis.angle()) {
            drawRoundRect(-13f, -4f, 13f, 4f, 4f, 4f, solid(dark))
            for (x in listOf(-5f, 0f, 5f)) drawCircle(x, 0f, 1.25f, solid(0xcaffffff.toInt()))
        }
        if (a == b) {
            drawCircle(a.x, a.y, 21f, solid(0x55ffffff))
            drawCircle(a.x, a.y, 20f, solid(dark))
        } else {
            drawLine(a.x, a.y, b.x, b.y, stroke(42f, 0x55ffffff))
            drawLine(a.x, a.y, b.x, b.y, stroke(40f, dark))
            at((a + b) * .5f, axis.angle()) {
                drawLine(0f, -7f, 0f, 7f, stroke(1f, 0x40ffffff))
            }
        }
        buttons.forEach { t -> at(t.at) { sign(t.action == Action.ADD, 7.5f, ivory, 2f) } }
    }

    private fun Canvas.hub(target: Target, playing: Boolean) =
        at(target.at) {
            val r = target.radius
            drawCircle(
                0f,
                0f,
                r + if (playing) 1.3f else 5f,
                solid(if (playing) 0x65ffffff else dark),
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
                label("Start", 0f, 13f, 16f, 55f, dark)
            }
        }

    private fun Canvas.crown(color: Int) {
        poly(
            color,
            1.9f,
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
        drawLine(-7f, 9.5f, 7f, 9.5f, stroke(1.9f, color))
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
