package dev.boomgar.lifetap

import android.graphics.Canvas
import dev.boomgar.lifetap.LifeTapTheme.Board
import dev.boomgar.lifetap.LifeTapTheme.Counter
import dev.boomgar.lifetap.LifeTapTheme.Damage
import dev.boomgar.lifetap.LifeTapTheme.Dial
import dev.boomgar.lifetap.LifeTapTheme.Pill
import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.model.Player
import kotlin.math.min
import kotlin.math.roundToInt

/** Both kinds of total share one silhouette. A partner reverses the crown disk. */
internal class CounterPainter : BoardDrawing() {
    fun drawStack(canvas: Canvas, ink: Int) =
        with(canvas) {
            drawCircle(0f, 0f, Pill.radius, solid(Pill.fill))
            poly(ink, Board.iconStroke, 0f, -10f, 11f, -4.6f, 0f, 1f, -11f, -4.6f, 0f, -10f)
            for (y in listOf(0f, 4.7f)) poly(ink, Board.iconStroke, -11f, y, 0f, y + 5.5f, 11f, y)
        }

    fun drawFlag(canvas: Canvas, layout: TableLayout, player: Player, t: Target) {
        val damage =
            if (t.action == Action.DAMAGE_TOTAL) layout.commanders.getValue(t.commander) else null
        val accent = (damage?.owner ?: player).tint.ink
        val mark = Damage.mark(accent, damage?.number ?: 1)
        val r = t.radius
        val x = t.extension
        val selected = layout.counterMenu?.selects(t) == true
        val collapse = if (selected) layout.outerProgress else 0f
        canvas.at(t.at, t.angle) {
            drawRoundRect(-x - r, -r, x + r - 2 * x * collapse, r, r, r, solid(Counter.flagFill))
            drawCircle(-x, 0f, r, solid(mark.fill))
            val border = r * Counter.borderFraction
            mark.border?.let { drawCircle(-x, 0f, r - border / 2f, stroke(border, it)) }
            at(Pt(-x, 0f), scale = r / TableMetrics.controlRadius) {
                if (damage == null) CounterIcons.draw(this, t.key, mark.ink) else crown(mark.ink)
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
        label(value.toString(), x, 0f, radius * Counter.valueSize, radius * Counter.valueWidth, ink)

    fun drawDial(canvas: Canvas, layout: TableLayout, dial: CounterDial) =
        with(canvas) {
            val progress = layout.outerProgress
            val ink = dial.player.tint.ink
            val selected = layout.seat(dial.player.id).controls.firstOrNull(dial.menu::selects)
            drawColor(faded(dark, (Counter.shade * progress).roundToInt()))
            if (selected != null) {
                if (dial.menu.key != null) drawFlag(this, layout, dial.player, selected)
                else
                    at(selected.at, selected.angle, selected.radius / TableMetrics.controlRadius) {
                        drawCircle(0f, 0f, Pill.radius, solid(ink))
                        drawStack(this, dark)
                    }
            }
            fading(progress) {
                at(dial.center) {
                    drawCircle(
                        0f,
                        0f,
                        dial.radius + Board.menuOutlineWidth,
                        solid(Board.menuOutline),
                    )
                    drawCircle(0f, 0f, dial.radius, solid(Dial.ring))
                    spokes(dial.center, dial.wedges, dial.inner, dial.radius, progress)
                    drawCircle(0f, 0f, dial.inner, solid(dark))
                    drawCircle(
                        0f,
                        0f,
                        dial.inner,
                        stroke(Dial.separatorWidth, faded(ink, Dial.separatorOpacity)),
                    )
                }
                for (t in dial.wedges) {
                    val scale = min(1f, t.radius / TableMetrics.menuButtonRadius)
                    at(t.at, dial.angle, scale) {
                        when (t.action) {
                            Action.COUNTER_PICK -> {
                                if (t.key in dial.player.counters)
                                    drawCircle(
                                        0f,
                                        0f,
                                        Counter.iconDisk,
                                        solid(faded(ink, Counter.activeWash)),
                                    )
                                at(Pt(0f, 0f), scale = Counter.pickerIconScale) {
                                    CounterIcons.draw(this, t.key, ink)
                                }
                            }
                            Action.COUNTER_CUSTOM ->
                                label("Aa", 0f, 0f, Counter.letterSize, 38f, ink)
                            Action.COUNTER_CHAR ->
                                label(t.key, 0f, 0f, Counter.letterSize, 38f, ink)
                            Action.COUNTER_UP,
                            Action.COUNTER_DOWN ->
                                sign(
                                    t.action == Action.COUNTER_UP,
                                    Counter.signRadius,
                                    ink,
                                    Dial.actionStroke,
                                )
                            else -> Unit
                        }
                    }
                }
                if (dial.menu.name != null) nameControls(dial, ink)
                else if (dial.menu.key == null)
                    at(dial.center, 45f) {
                        sign(true, dial.inner * .21f, ink, Dial.actionStroke)
                    }
            }
            if (dial.menu.key != null) {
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
                        drawCircle(0f, 0f, radius, solid(Counter.flagFill))
                        quantity(dial.value, 0f, radius, ink)
                    }
                }
            }
        }

    private fun Canvas.nameControls(dial: CounterDial, ink: Int) {
        val draft = requireNotNull(dial.menu.name)
        at(dial.center, dial.angle) {
            label(
                draft.text.ifEmpty { "Name" },
                0f,
                -dial.inner * .31f,
                Counter.letterSize,
                dial.inner * 1.64f,
                ink,
            )
        }
        for (t in dial.middle) at(t.at, dial.angle, t.radius / TableMetrics.menuButtonRadius) {
            val save = t.action == Action.COUNTER_SAVE
            fading(if (save && draft.key.isBlank()) Dial.inactiveOpacity / 255f else 1f) {
                drawCircle(
                    0f,
                    0f,
                    TableMetrics.controlRadius,
                    solid(if (save) Dial.confirmFill else Dial.cancelFill),
                )
                if (save) poly(Dial.confirmInk, Dial.actionStroke, -10f, 0f, -3f, 7f, 10f, -8f)
                else at(Pt(0f, 0f), 45f) { sign(true, 12f, Dial.cancelInk, Dial.actionStroke) }
            }
        }
    }
}
