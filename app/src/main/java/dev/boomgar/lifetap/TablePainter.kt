package dev.boomgar.lifetap

import android.graphics.*
import androidx.core.graphics.withClip
import androidx.core.graphics.withSave
import dev.boomgar.lifetap.LifeTapTheme.Board as Style
import dev.boomgar.lifetap.LifeTapTheme.Damage
import dev.boomgar.lifetap.LifeTapTheme.Dial
import dev.boomgar.lifetap.LifeTapTheme.Pill
import dev.boomgar.lifetap.LifeTapTheme.Roll
import dev.boomgar.lifetap.LifeTapTheme.Text as Type
import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.geometry.direction
import dev.boomgar.lifetap.model.*
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** Draws in the same dp coordinate space used for hit testing in [TableLayout]. */
internal class TablePainter {
    private var last: TableRenderer? = null

    fun draw(
        canvas: Canvas,
        layout: TableLayout,
        deltas: Map<Int, Int>,
        roll: RollFrame? = null,
        cornerRadii: FloatArray? = null,
    ) {
        val renderer =
            last?.takeIf { it.theme == layout.theme }
                ?: TableRenderer(layout.theme).also { last = it }
        renderer.draw(canvas, layout, deltas, roll, cornerRadii)
    }
}

/** Reuse paints and contours between frames without keeping a global mutable theme. */
private class TableRenderer(theme: TableTheme) : BoardDrawing(theme) {
    private val counters = CounterPainter(theme)
    private val themes = ThemePainter(theme)
    private val sections = SeatContours()
    private val outlines = SeatContours(Style.highlightInset)

    fun draw(
        canvas: Canvas,
        layout: TableLayout,
        deltas: Map<Int, Int>,
        roll: RollFrame? = null,
        cornerRadii: FloatArray? = null,
    ) {
        val board = layout.board
        val players = layout.game.players
        val slices = sections.pathsFor(board, if (roll?.winner != null) cornerRadii else null)
        val source = layout.damageSource
        val progress = layout.damageProgress
        val highlight = source?.let {
            val accent = theme.tint(layout.commanders.getValue(it.commander).owner).ink
            faded(accent, (255f * progress).roundToInt())
        }

        // Paint connections above the dividers but below every control and number.
        canvas.drawColor(theme.base)
        players.forEachIndexed { i, p ->
            val path = slices[i]
            val sector = board.sectors[i]
            val tint = theme.tint(p)
            if (tint.light == tint.dark) {
                canvas.drawPath(path, solid(tint.light))
                return@forEachIndexed
            }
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
        }
        if (source != null && highlight != null && roll == null) {
            canvas.dividingLines(layout)
            val pen = stroke(Style.highlightWidth, highlight)
            for ((index, pill) in layout.scorePills.withIndex()) {
                if (pill == null) continue
                canvas.highlightSeat(layout, index, cornerRadii, highlight)
                val edge = pill.edgeToward(source.at)
                val end = source.at + (edge - source.at) * progress
                canvas.drawLine(source.at.x, source.at.y, end.x, end.y, pen)
            }
        }
        layout.seats.forEachIndexed { i, seat ->
            val p = players[i]
            val tint = theme.tint(p)
            val path = slices[i]
            canvas.withClip(path) {
                if (roll != null) {
                    val first = roll.winner == p.id
                    if (first) {
                        canvas.drawColor(theme.winnerWash)
                        canvas.highlightSeat(layout, i, cornerRadii, theme.ink)
                    }
                    canvas.rollValue(seat, roll.values[p.id], first, tint.ink)
                    if (roll.winner != null && !first) canvas.drawColor(Roll.otherShade)
                    return@withClip
                }
                val receiving = source != null && p.id != source.id
                val scoreInk =
                    if (receiving && progress >= Damage.switchInkAt) theme.base else tint.ink
                layout.scorePills[i]?.let {
                    canvas.drawPath(it.path(), solid(highlight ?: theme.pill))
                }
                canvas.at(seat.number, seat.rotation) {
                    val scale = seat.size / TableMetrics.scoreSize
                    label(
                        p.life.toString().replace('-', '−'),
                        0f,
                        0f,
                        seat.size,
                        Type.scoreWidth * scale,
                        scoreInk,
                        glow = if (receiving) null else theme.glow,
                    )
                }
                val delta = deltas[p.id] ?: 0
                if (source == null) canvas.controls(layout, seat, p, delta)
                else {
                    val normal = layout.normalSeats[i]
                    canvas.fading((1f - progress / Damage.fadeToolsBy).coerceAtLeast(0f)) {
                        val leaving =
                            normal.controls.filter {
                                it != source &&
                                    it.action != Action.DAMAGE_TOTAL &&
                                    (!receiving ||
                                        (it.action != Action.UP && it.action != Action.DOWN))
                            }
                        controls(layout, normal.copy(controls = leaving), p, delta)
                    }
                    canvas.controls(layout, seat, p, delta, scoreInk)
                }
            }
        }
        // Shade the seats before drawing the frame so the spokes and rim meet in the same ink.
        val shade =
            if (layout.outer == Action.THEMES) layout.menuProgress * (1f - layout.outerProgress)
            else maxOf(layout.menuProgress, layout.outerProgress)
        if (roll == null && shade > 0f)
            canvas.drawColor(faded(theme.base, (Dial.boardShade * shade).roundToInt()))
        if (source == null || roll != null) canvas.dividingLines(layout)
        if (roll != null) return
        if (!layout.game.playing) {
            val remaining = 1f - layout.outerProgress
            canvas.fading(remaining * remaining * remaining) {
                board.ends.forEachIndexed { index, end ->
                    divider(layout.hub, end, layout.dividers.filter { it.ray == index })
                }
            }
        }
        if (layout.counterDial != null) counters.drawDial(canvas, layout, layout.counterDial)
        else if (source == null) canvas.hub(layout)
        else {
            val scale = 1f - progress
            if (scale > 0f)
                canvas.withSave {
                    scale(scale, scale, board.center.x, board.center.y)
                    hub(layout)
                }
        }
    }

    private fun Canvas.highlightSeat(layout: TableLayout, index: Int, radii: FloatArray?, ink: Int) {
        val outline = outlines.pathsFor(layout.board, radii)[index]
        drawPath(outline, stroke(Style.highlightWidth, ink))
    }

    private fun Canvas.dividingLines(layout: TableLayout) {
        layout.board.ends.forEach { end ->
            drawLine(
                layout.board.center.x,
                layout.board.center.y,
                end.x,
                end.y,
                dividerPen(),
            )
        }
    }

    private fun Canvas.commanderMark(display: CommanderDisplay, target: Target, selected: Float) {
        val accent = theme.tint(display.owner).ink
        val mark = Damage.mark(theme.base, accent, display.number)
        val r = Pill.radius
        if (selected > 0f) {
            val outside = r + (Damage.selectedGap + Damage.selectedStroke) * selected
            drawCircle(0f, 0f, outside, solid(accent))
            drawCircle(0f, 0f, outside - Damage.selectedStroke * selected, solid(theme.base))
        }
        drawCircle(0f, 0f, r, solid(mark.fill))
        mark.border?.let { drawCircle(0f, 0f, r - Damage.outline / 2f, stroke(Damage.outline, it)) }
        commanderSymbol(display, mark.ink, target.caption)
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
            solid(theme.pill),
        )
    }

    private fun ScorePill.path() =
        Path().apply {
            addRoundRect(-width, -height, width, height, corner, corner, Path.Direction.CW)
            transform(
                Matrix().apply {
                    setRotate(angle)
                    postTranslate(center.x, center.y)
                }
            )
        }

    private fun Canvas.controls(
        layout: TableLayout,
        seat: SeatLayout,
        player: Player,
        delta: Int,
        scoreInk: Int = theme.tint(player).ink,
    ) {
        val playing = layout.game.playing
        val ink = theme.tint(player).ink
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
            // The active counter is painted once above the dimmed board.
            if (layout.counterMenu?.selects(t) == true) continue
            if (t.action == Action.COUNTER_VALUE || t.action == Action.DAMAGE_TOTAL) {
                counters.drawFlag(this, layout, player, t)
                continue
            }
            at(t.at, t.angle, t.radius / TableMetrics.controlRadius) {
                when (t.action) {
                    Action.UP,
                    Action.DOWN -> {
                        val up = t.action == Action.UP
                        // Replace just the active sign with its running change.
                        if (delta != 0 && up == (delta > 0)) {
                            val text = (if (up) "+" else "−") + abs(delta.toLong())
                            label(text, 0f, 0f, Type.delta, 94f, scoreInk)
                        } else
                            sign(
                                up,
                                Style.lifeSignRadius,
                                faded(scoreInk, Style.signOpacity),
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
                    Action.ROTATE -> {
                        toolDisk()
                        rotateIcon(ink)
                    }
                    Action.MORE,
                    Action.LESS ->
                        sign(
                            t.action == Action.MORE,
                            Style.commanderSignRadius,
                            if (layout.atCommanderLimit(t)) faded(ink, Dial.inactiveOpacity)
                            else ink,
                            Style.iconStroke,
                        )
                    Action.CROWN ->
                        commanderMark(
                            layout.commanders.getValue(t.commander),
                            t,
                            if (t == layout.damageSource) layout.damageProgress else 0f,
                        )
                    Action.COMMANDERS -> {
                        val color =
                            if (player.commanders.isEmpty()) faded(ink, Style.disabledCrownOpacity)
                            else ink
                        crownLabel(t.caption, color)
                    }
                    Action.COUNTERS -> counters.drawStack(this, ink)
                    else -> Unit
                }
            }
        }
    }

    private fun Canvas.divider(hub: Target, end: Pt, buttons: List<Target>) {
        val center = hub.at
        if (buttons.isEmpty()) return
        val a = buttons.first().at
        val b = buttons.last().at
        val axis = end - center
        val outward = axis * (1f / axis.length())
        // The grip is on the draggable line, outside either tap target.
        val radius = buttons.first().radius
        val inside = radius - Style.dividerStroke / 2f
        val innerGap = (a - center).length() - hub.radius
        val outerGap = (end - b).length()
        val grip =
            if (innerGap >= outerGap) a - outward * min(Style.gripOffset, (innerGap + inside) * .5f)
            else b + outward * min(Style.gripOffset, (outerGap + inside) * .5f)
        at(grip, axis.angle()) {
            val r = Style.gripRadius
            drawRoundRect(
                -Style.gripHalfLength,
                -r,
                Style.gripHalfLength,
                r,
                r,
                r,
                solid(theme.divider),
            )
            for (x in listOf(-5f, 0f, 5f)) drawCircle(x, 0f, 1.25f, solid(theme.base))
        }
        at((a + b) * .5f, axis.angle()) {
            val w = (b - a).length() / 2f + inside
            drawRoundRect(-w, -inside, w, inside, inside, inside, solid(theme.base))
            drawRoundRect(-w, -inside, w, inside, inside, inside, dividerPen())
            if (a != b) drawLine(0f, -7f, 0f, 7f, separatorPen())
        }
        buttons.forEach { t ->
            at(t.at) {
                sign(
                    t.action == Action.ADD,
                    Style.dividerSignRadius,
                    theme.accent,
                    Style.iconStroke,
                )
            }
        }
    }

    private fun Canvas.hub(layout: TableLayout) {
        val hub = layout.hub
        if (!layout.game.playing && layout.outerProgress == 0f) {
            startButton(hub)
            return
        }
        drawRings(layout) { t ->
            if (t.action == Action.PICK_THEME) {
                themes.sample(this, LifeTapTheme.byId(t.key))
            } else if (t.action == Action.ROLL_DIE) {
                dieLabel(t.caption, t.sides == layout.dieResult?.sides)
            } else if (t.checked != null) {
                preference(t, t.checked)
            } else {
                val dim = if (layout.setupPicker || t.action == layout.outer) 0f else layout.outerProgress
                scale(Dial.menuIconScale, Dial.menuIconScale)
                toolDisk(theme.base)
                menuIcon(t.action, Dial.iconInk(theme, t.action, dim))
            }
        }
        at(hub.at, scale = layout.dialScale) {
            if (layout.game.playing) menuToggle(layout.menuProgress)
            else if (layout.setupPicker) {
                closeMark(theme.ink)
            } else {
                scale(Dial.menuIconScale, Dial.menuIconScale)
                crown(theme.ink)
                slash(theme.ink, theme.base)
            }
        }
        if (!layout.game.playing) fading(1f - layout.outerProgress) { startButton(hub) }
    }

    private fun Canvas.slash(ink: Int, surface: Int) {
        drawLine(-12f, -12f, 12f, 12f, stroke(Dial.slashGap, surface))
        drawLine(-12f, -12f, 12f, 12f, stroke(Style.iconStroke, ink))
    }

    private fun Canvas.preference(t: Target, enabled: Boolean) {
        val ink = theme.actionInk(t.action)
        at(Pt(0f, Dial.preferenceIconY)) {
            if (t.action == Action.TOGGLE_ROTATION) {
                at(Pt(0f, 0f), scale = .67f) { crown(ink) }
                at(Pt(0f, 0f), scale = 1.4f) { rotateIcon(ink) }
            } else twentySidedDie(ink)
            if (!enabled) slash(ink, theme.ring)
        }
        label(t.caption, 0f, Dial.preferenceLabelY, Type.preference, Dial.preferenceLabelWidth, ink)
    }

    private fun Canvas.dieLabel(caption: String, rolled: Boolean) {
        val w = Dial.resultHalfWidth
        val h = Dial.resultHalfHeight
        val ink = theme.actionInk(Action.ROLL_DIE)
        if (rolled) drawRoundRect(-w, -h, w, h, h, h, solid(ink))
        label(
            caption,
            0f,
            0f,
            if (rolled) Type.dieResult else Type.die,
            2 * w - 8f,
            if (rolled) theme.base else ink,
            markOrientation = rolled,
        )
    }

    private fun Canvas.startButton(hub: Target) =
        at(hub.at) {
            drawCircle(0f, 0f, hub.radius, solid(theme.accent))
            drawCircle(0f, 0f, hub.radius, dividerPen())
            val scale = hub.radius / TableMetrics.hubRadius
            scale(scale, scale)
            path.rewind()
            path.moveTo(-6f, -20f)
            path.lineTo(10f, -10f)
            path.lineTo(-6f, 0f)
            path.close()
            drawPath(path, solid(theme.base))
            drawPath(path, stroke(Style.iconStroke, theme.base))
            label("Start", 0f, 13f, Type.start, 55f, theme.base)
        }

    private fun Canvas.menuToggle(progress: Float) {
        if (progress < 1f) {
            val dots = solid(faded(theme.accent, ((1f - progress) * 255f).roundToInt()))
            for (i in -1..1) drawCircle(
                i * Dial.dotSpacing * (1f - progress),
                0f,
                Dial.dotRadius,
                dots,
            )
        }
        if (progress > 0f) {
            withSave {
                rotate(45f * progress)
                sign(
                    true,
                    Dial.symbolRadius * progress,
                    faded(theme.ink, (255f * progress).roundToInt()),
                    Dial.actionStroke,
                )
            }
        }
    }

    private fun Canvas.menuIcon(action: Action, color: Int) {
        when (action) {
            Action.DICE -> {
                drawRoundRect(-11f, -11f, 11f, 11f, 4f, 4f, stroke(Style.iconStroke, color))
                drawCircle(0f, 0f, 1.7f, solid(color))
                for (x in -5..5 step 10) for (y in -5..5 step 10) drawCircle(
                    x.toFloat(),
                    y.toFloat(),
                    1.7f,
                    solid(color),
                )
            }
            Action.RESTART -> {
                drawArc(
                    -10f,
                    -10f,
                    10f,
                    10f,
                    192f,
                    307f,
                    false,
                    stroke(Style.iconStroke, color),
                )
                poly(color, Style.iconStroke, -10f, -10f, -10f, -2f, -2f, -2f)
            }
            Action.PENCIL -> {
                poly(
                    color,
                    Style.iconStroke,
                    -10f,
                    10f,
                    -8f,
                    3f,
                    5f,
                    -10f,
                    10f,
                    -5f,
                    -3f,
                    8f,
                    -10f,
                    10f,
                )
                drawLine(2f, -7f, 7f, -2f, line)
            }
            Action.THEMES -> themes.brush(this, color)
            Action.PREFERENCES -> {
                path.rewind()
                repeat(8) { tooth ->
                    val axis = tooth * 45f
                    fun vertex(offset: Float, radius: Float) {
                        val p = direction(axis + offset) * radius
                        if (tooth == 0 && offset == -15f) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                    }
                    vertex(-15f, 9f)
                    vertex(-9f, 12f)
                    vertex(9f, 12f)
                    vertex(15f, 9f)
                }
                path.close()
                drawPath(path, stroke(Style.iconStroke, color))
                drawCircle(0f, 0f, 4f, line)
            }
            else -> Unit
        }
    }

    private fun Canvas.rollValue(seat: SeatLayout, value: Int?, first: Boolean, ink: Int) {
        at(seat.number, seat.rotation, seat.size / TableMetrics.scoreSize) {
            val color = if (first) theme.ink else ink
            at(Pt(0f, -TableMetrics.signOffset)) { twentySidedDie(color) }
            label(
                value?.toString() ?: "–",
                0f,
                0f,
                TableMetrics.scoreSize,
                Type.scoreWidth,
                color,
                glow = theme.glow,
            )
            if (first) {
                val w = Roll.badgeHalfWidth
                val h = Roll.badgeHalfHeight
                at(Pt(0f, TableMetrics.signOffset)) {
                    drawRoundRect(-w, -h, w, h, h, h, solid(theme.ink))
                    label("FIRST", 0f, 0f, Type.first, 2f * w - h, theme.base)
                }
            }
        }
    }

    private fun Canvas.twentySidedDie(color: Int) {
        val pen = Roll.dieStroke
        poly(color, pen, 0f, -13f, 11f, -6f, 11f, 6f, 0f, 13f, -11f, 6f, -11f, -6f, 0f, -13f)
        poly(color, pen, 0f, -8f, 7f, 4f, -7f, 4f, 0f, -8f)
        poly(color, pen, -11f, -6f, 0f, -8f, 11f, -6f)
        poly(color, pen, -11f, -6f, -7f, 4f, 0f, 13f, 7f, 4f, 11f, -6f)
        drawLine(0f, -13f, 0f, -8f, line)
        drawLine(-11f, 6f, -7f, 4f, line)
        drawLine(11f, 6f, 7f, 4f, line)
    }

    private fun Canvas.rotateIcon(color: Int) {
        drawArc(-9f, -9f, 9f, 9f, 8f, 322f, false, stroke(Style.iconStroke, color))
        poly(color, Style.iconStroke, 1f, -4.5f, 7.8f, -4.5f, 7.8f, -11.3f)
    }
}
