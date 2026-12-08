package dev.boomgar.lifetap

import android.graphics.Canvas
import dev.boomgar.lifetap.LifeTapTheme.Board
import dev.boomgar.lifetap.LifeTapTheme.Counter
import dev.boomgar.lifetap.LifeTapTheme.Damage
import dev.boomgar.lifetap.LifeTapTheme.Dial
import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.model.Player

/** Both kinds of total share one silhouette. A partner reverses the crown disk. */
internal class CounterPainter(theme: TableTheme) : BoardDrawing(theme) {
    fun drawStack(canvas: Canvas, ink: Int, surface: Int = theme.pill) =
        with(canvas) {
            toolDisk(surface)
            poly(ink, Board.iconStroke, 0f, -10f, 11f, -4.6f, 0f, 1f, -11f, -4.6f, 0f, -10f)
            for (y in listOf(0f, 4.7f)) poly(ink, Board.iconStroke, -11f, y, 0f, y + 5.5f, 11f, y)
        }

    fun drawFlag(canvas: Canvas, layout: TableLayout, player: Player, t: Target) {
        val damage =
            if (t.action == Action.DAMAGE_TOTAL) layout.commanders.getValue(t.commander) else null
        val accent = theme.tint(damage?.owner ?: player).ink
        val mark = Damage.mark(theme.base, accent, damage?.number ?: 1)
        val r = t.radius
        val x = t.extension
        val selected = layout.counterMenu?.selects(t) == true
        val collapse = if (selected) layout.outerProgress else 0f
        canvas.at(t.at, t.angle) {
            drawRoundRect(-x - r, -r, x + r - 2 * x * collapse, r, r, r, solid(theme.flagFill))
            drawCircle(-x, 0f, r, solid(mark.fill))
            val border = r * Counter.borderFraction
            mark.border?.let { drawCircle(-x, 0f, r - border / 2f, stroke(border, it)) }
            at(Pt(-x, 0f), scale = r / TableMetrics.controlRadius) {
                if (damage == null) CounterIcons.draw(this, t.key, mark.ink)
                else commanderSymbol(damage, mark.ink)
            }
            if (!selected) {
                val value =
                    if (damage != null) damage.commander.damage[player.id]
                    else player.counters[t.key]
                quantity(value ?: 0, x, r, accent)
            }
        }
    }

    private fun Canvas.quantity(value: Int, x: Float, radius: Float, ink: Int) =
        label(
            value.toString(),
            x,
            0f,
            radius * Counter.valueSize,
            radius * Counter.valueWidth,
            ink,
            glow = theme.glow,
        )

    fun drawDial(canvas: Canvas, layout: TableLayout, dial: CounterDial) =
        with(canvas) {
            val progress = layout.outerProgress
            val ink = theme.tint(dial.source?.owner ?: dial.player).ink
            val selected = layout.seat(dial.player.id).controls.firstOrNull(dial.menu::selects)
            if (selected != null) {
                if (dial.menu.editing) drawFlag(this, layout, dial.player, selected)
                else
                    at(selected.at, selected.angle, selected.radius / TableMetrics.controlRadius) {
                        drawStack(this, theme.base, ink)
                    }
            }
            drawRings(layout) { t ->
                when (t.action) {
                    Action.COUNTER_PICK -> {
                        if (t.key in dial.player.counters)
                            drawCircle(
                                0f,
                                0f,
                                Counter.iconDisk,
                                solid(faded(ink, Counter.activeWash)),
                            )
                        scale(Dial.menuIconScale, Dial.menuIconScale)
                        CounterIcons.draw(this, t.key, ink)
                    }
                    Action.COUNTER_CUSTOM -> label("Aa", 0f, 0f, Counter.letterSize, 38f, ink)
                    Action.COUNTER_CHAR -> label(t.key, 0f, 0f, Counter.letterSize, 42f, ink)
                    Action.COUNTER_UP,
                    Action.COUNTER_DOWN ->
                        sign(
                            t.action == Action.COUNTER_UP,
                            Dial.symbolRadius,
                            ink,
                            Dial.actionStroke,
                        )
                    else -> Unit
                }
            }
            if (!dial.menu.editing)
                at(dial.center, dial.angle, layout.dialScale) {
                    val draft = dial.menu.name
                    if (draft == null) closeMark(ink)
                    else {
                        val lines = draft.text.ifEmpty { "Name" }.chunked(8)
                        lines.forEachIndexed { i, text ->
                            val y = (i - (lines.size - 1) / 2f) * Counter.nameLineHeight
                            label(
                                text,
                                0f,
                                y,
                                Counter.letterSize,
                                TableMetrics.hubRadius * 1.6f,
                                ink,
                            )
                        }
                    }
                }
            if (dial.menu.editing) {
                // Draw once, above the moving seats and wheel, so the number crosses dividers
                // intact.
                val origin = layout.counterOrigin
                val start =
                    origin?.let { it.at + Pt(it.extension, 0f).rotate(it.angle) } ?: dial.center
                val from = origin?.radius ?: 0f
                val radius = from + (dial.inner - from) * progress
                // At zero the flag has gone. Fade the last value with the ring.
                fading(if (origin == null) progress else 1f) {
                    at(start + (dial.center - start) * progress, dial.angle) {
                        // Leave the shared hub divider intact as the number lands.
                        val inset = Board.separatorWidth * progress
                        if (progress < 1f && radius > inset)
                            drawCircle(0f, 0f, radius - inset, solid(theme.base))
                        quantity(dial.value, 0f, radius, ink)
                    }
                }
            }
        }
}
