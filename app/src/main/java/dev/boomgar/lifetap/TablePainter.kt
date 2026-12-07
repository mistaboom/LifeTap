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
import dev.boomgar.lifetap.model.*
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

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
    private val display = Path()
    private val slices = List(Game.MAX_PLAYERS) { Path() }
    private val dark = Style.dark
    private val ivory = Style.ivory

    fun draw(
        canvas: Canvas,
        layout: TableLayout,
        deltas: Map<Int, Int>,
        roll: RollFrame? = null,
        cornerRadii: FloatArray? = null,
    ) {
        val board = layout.board
        val players = layout.game.players
        val source = layout.damageSource
        val progress = layout.damageProgress
        val highlight = source?.let {
            val accent = layout.commanders.getValue(it.commander).owner.tint.ink
            faded(accent, (255f * progress).roundToInt())
        }

        // Paint connections above the dividers but below every control and number.
        canvas.drawColor(dark)
        players.forEachIndexed { i, p ->
            val path = slices[i]
            val sector = board.sectors[i]
            val tint = p.tint
            path.rewind()
            path.moveTo(board.center.x, board.center.y)
            for (point in sector.polygon) path.lineTo(point.x, point.y)
            path.close()
            // Stroke the intersection itself. Clipping a square outline to the physical
            // display would cut the stroke away entirely along each rounded corner.
            if (cornerRadii != null && p.id == roll?.winner) {
                display.rewind()
                display.addRoundRect(
                    0f,
                    0f,
                    board.width,
                    board.height,
                    cornerRadii,
                    Path.Direction.CW,
                )
                path.op(display, Path.Op.INTERSECT)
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
            for (recipient in layout.receivingCrowns) {
                val end = source.at + (recipient.at - source.at) * progress
                canvas.drawLine(
                    source.at.x,
                    source.at.y,
                    end.x,
                    end.y,
                    stroke(Damage.bridgeWidth, highlight),
                )
            }
        }
        layout.seats.forEachIndexed { i, seat ->
            val p = players[i]
            val tint = p.tint
            val path = slices[i]
            canvas.withClip(path) {
                if (roll != null) {
                    val first = roll.winner == p.id
                    if (first) {
                        canvas.drawColor(Roll.winnerWash)
                        canvas.drawPath(path, stroke(Roll.winnerStroke, ivory))
                    }
                    canvas.rollValue(seat, roll.values[p.id], first, tint.ink)
                    if (roll.winner != null && !first) canvas.drawColor(Roll.otherShade)
                    return@withClip
                }
                val receiving = source != null && p.id != source.id
                val scoreInk = if (receiving && progress >= Damage.switchInkAt) dark else tint.ink
                layout.scorePills[i]?.let {
                    canvas.drawPath(it.path(), solid(highlight ?: Pill.fill))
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
                    )
                }
                val delta = deltas[p.id] ?: 0
                if (source == null) canvas.controls(layout, seat, p, delta)
                else {
                    val normal = layout.normalSeats[i]
                    val keep =
                        if (receiving) layout.receivingCrowns.firstOrNull { it.id == p.id }
                        else source
                    val (visible, leaving) =
                        normal.controls.partition {
                            it == keep ||
                                it.action == Action.COUNTERS ||
                                it.action == Action.DAMAGE_TOTAL
                        }
                    canvas.fading((1f - progress / Damage.fadeToolsBy).coerceAtLeast(0f)) {
                        val extras =
                            if (receiving)
                                leaving.filter {
                                    it.action != Action.UP && it.action != Action.DOWN
                                }
                            else leaving
                        controls(layout, normal.copy(controls = extras), p, delta)
                    }
                    canvas.controls(
                        layout,
                        normal.copy(rotation = seat.rotation, controls = visible),
                        p,
                        delta,
                    )
                    if (receiving) canvas.controls(layout, seat, p, delta, scoreInk)
                }
            }
        }
        if (source == null || roll != null) canvas.dividingLines(layout)
        if (roll != null) return
        if (!layout.game.playing) {
            val remaining = 1f - layout.outerProgress
            canvas.fading(remaining * remaining * remaining) {
                board.ends.forEachIndexed { index, end ->
                    divider(board.center, end, layout.dividers.filter { it.ray == index })
                }
            }
        }
        if (source == null) canvas.hub(layout)
        else {
            val scale = 1f - progress
            if (scale > 0f)
                canvas.withSave {
                    scale(scale, scale, board.center.x, board.center.y)
                    hub(layout)
                }
        }
    }

    private fun Canvas.dividingLines(layout: TableLayout) {
        layout.board.ends.forEach { end ->
            drawLine(
                layout.board.center.x,
                layout.board.center.y,
                end.x,
                end.y,
                stroke(Style.dividerStroke, dark),
            )
        }
    }

    private fun Canvas.commanderMark(display: CommanderDisplay, target: Target, selected: Float) {
        val accent = display.owner.tint.ink
        val mark = Damage.mark(accent, display.number)
        val r = if (target.action == Action.CROWN) Pill.radius else TableMetrics.controlRadius
        if (selected > 0f) {
            val outside = r + (Damage.selectedGap + Damage.selectedStroke) * selected
            drawCircle(0f, 0f, outside, solid(accent))
            drawCircle(0f, 0f, outside - Damage.selectedStroke * selected, solid(dark))
        }
        drawCircle(0f, 0f, r, solid(mark.fill))
        mark.border?.let { drawCircle(0f, 0f, r - Damage.outline / 2f, stroke(Damage.outline, it)) }
        if (target.action == Action.CROWN) {
            crownLabel(target.caption, mark.ink)
            return
        }
        val amount = (display.commander.damage[target.id] ?: 0).toString()
        if (display.owner.commanders.size > 2) {
            // More than two partners can share a polarity. Match the index on their crown.
            label(
                "#${display.number}",
                0f,
                -9f,
                Damage.partnerIndexSize,
                Damage.numberWidth,
                mark.ink,
                markOrientation = false,
            )
            label(amount, 0f, 4f, Damage.indexedDamageSize, Damage.numberWidth, mark.ink)
        } else label(amount, 0f, 0f, Type.damage, Damage.numberWidth, mark.ink)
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
        scoreInk: Int = player.tint.ink,
    ) {
        val playing = layout.game.playing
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
            val angle = if (t.action == Action.DAMAGE_TOTAL) seat.rotation else t.angle
            at(t.at, angle, t.radius / TableMetrics.controlRadius) {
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
                    Action.DAMAGE_TOTAL ->
                        commanderMark(
                            layout.commanders.getValue(t.commander),
                            t,
                            if (t == layout.damageSource) layout.damageProgress else 0f,
                        )
                    Action.COMMANDERS -> {
                        if (playing) pill(Pill.radius, Pill.radius)
                        val color =
                            if (player.commanders.isEmpty()) faded(ink, Style.disabledCrownOpacity)
                            else ink
                        crownLabel(t.caption, color)
                    }
                    Action.COUNTERS -> counter(player, ink)
                    else -> Unit
                }
            }
        }
    }

    private fun Canvas.crownLabel(caption: String, color: Int) {
        if (caption.isEmpty()) crown(color)
        else if (caption == "+") label("+", 0f, 0f, Type.more, 28f, color)
        else {
            at(Pt(-5f, 0f), scale = .77f) { crown(color) }
            label(caption, 9f, 1f, Type.partner, 12f, color)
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

    private fun Canvas.hub(layout: TableLayout) {
        val hub = layout.hub
        if (layout.outerProgress > 0f) outerRing(layout)
        if (!layout.game.playing) {
            if (layout.outer == Action.DISABLE && layout.outerProgress > 0f) {
                at(hub.at) {
                    drawCircle(
                        0f,
                        0f,
                        hub.radius + Style.menuOutlineWidth,
                        solid(Style.menuOutline),
                    )
                    drawCircle(0f, 0f, hub.radius, solid(dark))
                    scale(Dial.removalScale, Dial.removalScale)
                    crown(ivory)
                    drawLine(-12f, -12f, 12f, 12f, stroke(Dial.slashGap, dark))
                    drawLine(-12f, -12f, 12f, 12f, stroke(Dial.iconStroke, ivory))
                }
                fading(1f - layout.outerProgress) { startButton(hub) }
            } else startButton(hub)
            return
        }
        val progress = layout.menuProgress.coerceIn(0f, 1f)
        val radius = layout.menuRadius
        // Delay the outer icons until there is space between them and the close button.
        val reveal =
            ((progress - Dial.iconRevealStart) / (1f - Dial.iconRevealStart)).coerceIn(0f, 1f)
        at(hub.at) {
            drawCircle(0f, 0f, radius + Style.menuOutlineWidth, solid(Style.menuOutline))
            drawCircle(0f, 0f, radius, solid(dark))
            if (reveal > 0f) {
                val centerRadius = hub.radius * Dial.centerRadiusFraction
                drawCircle(
                    0f,
                    0f,
                    centerRadius,
                    solid(faded(ivory, (reveal * Dial.centerFillOpacity).roundToInt())),
                )
                spokes(hub.at, layout.menuButtons, centerRadius, radius, reveal)
            }
            menuToggle(progress)
        }
        if (reveal == 0f) return
        for (target in layout.menuButtons) {
            val dim = if (target.action == layout.outer) 0f else layout.outerProgress
            val opacity = 255f - dim * (255 - Dial.inactiveOpacity)
            val color = faded(ivory, (opacity * reveal).roundToInt())
            at(target.at, scale = reveal) {
                menuIcon(target.action, color)
            }
        }
    }

    /** Bisect adjacent targets, matching the nearest-button rule used for touches. */
    private fun Canvas.spokes(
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

    /** Paint behind the inner disk. Its edge masks the center of the expanding ring. */
    private fun Canvas.outerRing(layout: TableLayout) {
        val r = layout.outerRadius
        val progress = layout.outerProgress
        val scale = min(progress, (r - layout.menuRadius) / Dial.ringDesignWidth)
        if (scale <= 0f) return
        at(layout.hub.at) {
            drawCircle(0f, 0f, r + Style.menuOutlineWidth, solid(Style.menuOutline))
            if (layout.outer == Action.DICE) {
                drawCircle(0f, 0f, r, solid(Dial.ring))
            } else {
                drawCircle(0f, 0f, r, solid(Dial.cancelFill))
                drawArc(-r, -r, r, r, -90f, 180f, true, solid(Dial.confirmFill))
            }
            spokes(layout.hub.at, layout.outerButtons, layout.menuRadius, r, progress)
        }
        for (target in layout.outerButtons) {
            at(target.at, target.angle, scale) {
                when (target.action) {
                    Action.ROLL_DIE ->
                        dieLabel(target.caption, target.sides == layout.dieResult?.sides)
                    Action.EDIT_LAYOUT,
                    Action.CONFIRM_DISABLE,
                    Action.CONFIRM ->
                        poly(Dial.confirmInk, Dial.actionStroke, -12f, 0f, -4f, 8f, 12f, -9f)
                    Action.CANCEL -> {
                        rotate(45f)
                        sign(true, 14f, Dial.cancelInk, Dial.actionStroke)
                    }
                    else -> Unit
                }
            }
        }
    }

    private fun Canvas.dieLabel(caption: String, rolled: Boolean) {
        val w = Dial.resultHalfWidth
        val h = Dial.resultHalfHeight
        if (rolled) drawRoundRect(-w, -h, w, h, h, h, solid(Dial.resultFill))
        label(
            caption,
            0f,
            0f,
            if (rolled) Type.dieResult else Type.die,
            2 * w - 8f,
            if (rolled) dark else ivory,
        )
    }

    private fun Canvas.startButton(hub: Target) =
        at(hub.at) {
            drawCircle(0f, 0f, hub.radius + Style.startOutlineWidth, solid(dark))
            drawCircle(0f, 0f, hub.radius, solid(ivory))
            path.rewind()
            path.moveTo(-6f, -20f)
            path.lineTo(10f, -10f)
            path.lineTo(-6f, 0f)
            path.close()
            drawPath(path, solid(dark))
            drawPath(path, stroke(1.6f, dark))
            label("Start", 0f, 13f, Type.start, 55f, dark)
        }

    private fun Canvas.menuToggle(progress: Float) {
        if (progress < 1f) {
            val dots = solid(faded(ivory, ((1f - progress) * 255f).roundToInt()))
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
                    9f * progress,
                    faded(ivory, (255f * progress).roundToInt()),
                    Dial.iconStroke,
                )
            }
        }
    }

    private fun Canvas.menuIcon(action: Action, color: Int) {
        when (action) {
            Action.DICE -> {
                drawRoundRect(-11f, -11f, 11f, 11f, 4f, 4f, stroke(Dial.iconStroke, color))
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
                    stroke(Dial.iconStroke, color),
                )
                poly(color, Dial.iconStroke, -10f, -10f, -10f, -2f, -2f, -2f)
            }
            Action.PENCIL -> {
                poly(
                    color,
                    Dial.iconStroke,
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
            Action.MENU -> {
                for (y in -7..7 step 7) drawLine(
                    -11f,
                    y.toFloat(),
                    11f,
                    y.toFloat(),
                    stroke(Dial.iconStroke, color),
                )
            }
            else -> Unit
        }
    }

    private fun Canvas.rollValue(seat: SeatLayout, value: Int?, first: Boolean, ink: Int) {
        at(seat.number, seat.rotation, seat.size / TableMetrics.scoreSize) {
            val color = if (first) ivory else ink
            at(Pt(0f, -TableMetrics.signOffset)) { twentySidedDie(color) }
            label(
                value?.toString() ?: "–",
                0f,
                0f,
                TableMetrics.scoreSize,
                Type.scoreWidth,
                color,
                markOrientation = false,
            )
            if (first) {
                val w = Roll.badgeHalfWidth
                val h = Roll.badgeHalfHeight
                at(Pt(0f, TableMetrics.signOffset)) {
                    drawRoundRect(-w, -h, w, h, h, h, solid(ivory))
                    label("FIRST", 0f, 0f, Type.first, 2f * w - h, dark)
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
        markOrientation: Boolean = true,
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

    private fun solid(color: Int) = fill.apply { this.color = color }

    private fun stroke(width: Float, color: Int) = line.apply {
        strokeWidth = width
        this.color = color
    }

    private fun faded(color: Int, alpha: Int) = (color and 0xffffff) or (alpha shl 24)

    /** Fade a complete control as a unit, so its overlapping strokes stay opaque to one another. */
    private inline fun Canvas.fading(opacity: Float, draw: Canvas.() -> Unit) {
        if (opacity <= 0f) return
        if (opacity >= 1f) return draw()
        val saved = saveLayerAlpha(null, (255f * opacity).roundToInt())
        draw()
        restoreToCount(saved)
    }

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
