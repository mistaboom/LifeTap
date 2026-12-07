package dev.boomgar.lifetap

import android.content.Context
import android.graphics.Canvas
import android.view.*
import androidx.core.graphics.withScale
import androidx.core.view.ViewCompat
import dev.boomgar.lifetap.geometry.*
import dev.boomgar.lifetap.model.*
import kotlin.math.roundToInt

/** A separate press per pointer lets two people change life at the same time. */
internal class TableView(
    context: Context,
    private val current: () -> Game,
    private val change: (Game) -> Unit,
    private val show: (Panel) -> Unit,
) : View(context) {
    private val density = resources.displayMetrics.density
    private val slop = ViewConfiguration.get(context).scaledTouchSlop / density
    private val painter = TablePainter()
    private val presses = mutableMapOf<Int, Press>()
    private val deltas = mutableMapOf<Int, Int>()
    private val clearDelta = mutableMapOf<Int, Runnable>()
    private var cached: TableLayout? = null
    private var blocked = false
    private var ghost: Pt? = null
    private var crown: Int? = null
    private val accessibility = TableAccessibility(this, density, ::scene, ::activate)

    init {
        isFocusable = true
        ViewCompat.setAccessibilityDelegate(this, accessibility)
    }

    private class Press(val start: Pt, val layout: TableLayout, val target: Target) {
        var moved = false
        var held = false
        var timer: Runnable? = null
    }

    fun sync(game: Game, modal: Boolean) {
        blocked = modal
        if (modal) cancelTouches()
        if (cached?.game != game) {
            accessibility.invalidateRoot()
        }
        invalidate()
    }

    private fun scene(): TableLayout {
        val game = current()
        return cached?.takeIf { it.game == game }
            ?: TableLayout(
                    game,
                    width.coerceAtLeast(1) / density,
                    height.coerceAtLeast(1) / density,
                    cached,
                )
                .also { cached = it }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        cached = null
        cancelTouches()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.withScale(density, density) {
            painter.draw(canvas, scene(), ghost, crown, deltas)
        }
    }

    private fun tick() {
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    private fun life(t: Target, amount: Int) {
        val delta = if (t.action == Action.UP) amount else -amount
        change(current().adjustLife(t.id, delta))
        deltas[t.id] = (deltas[t.id] ?: 0) + delta
        clearDelta.remove(t.id)?.let(::removeCallbacks)
        val clear = Runnable {
            deltas.remove(t.id)
            clearDelta.remove(t.id)
            invalidate()
        }
        clearDelta[t.id] = clear
        postDelayed(clear, 1300)
        tick()
        invalidate()
    }

    private fun activate(t: Target, long: Boolean = false) {
        val game = current()
        val p = game.players.find { it.id == t.id }
        when (t.action) {
            Action.HUB -> if (game.playing) show(Panel.Menu) else change(game.start())
            Action.UP,
            Action.DOWN -> life(t, if (long) 10 else 1)
            Action.ROTATE ->
                change(game.update(t.id) { it.copy(rotation = (it.rotation + 45).mod(360)) })
            Action.ADD -> change(game.addPlayer(t.extra))
            Action.REMOVE -> show(Panel.Remove(t.extra))
            Action.NUMBER -> show(Panel.Seat(t.id))
            Action.MORE -> change(game.addCommander(t.id))
            Action.LESS ->
                if (p != null && p.commanders.size > 1)
                    change(game.removeCommander(t.id, p.commanders.lastIndex))
                else show(Panel.Disable)
            Action.COMMANDERS -> show(Panel.Commanders(t.id))
            Action.CROWN -> show(Panel.CommanderInfo(t.id, t.extra))
            Action.COUNTERS -> show(Panel.Counters(t.id))
            Action.DIVIDER -> Unit
        }
        invalidate()
    }

    private fun down(id: Int, point: Pt) {
        val layout = scene()
        val t = layout.hit(point)
        if (
            presses.isNotEmpty() &&
                (!layout.game.playing ||
                    t.action !in lifeActions ||
                    presses.values.any { it.target.action !in lifeActions })
        )
            return
        val press = Press(point, layout, t)
        presses[id] = press
        if (t.action in lifeActions) {
            val task =
                object : Runnable {
                    override fun run() {
                        if (presses[id] !== press || press.moved || blocked) return
                        press.held = true
                        life(t, 10)
                        postDelayed(this, 520)
                    }
                }
            press.timer = task
            postDelayed(task, ViewConfiguration.getLongPressTimeout().toLong())
        }
    }

    private fun move(press: Press, point: Pt) {
        if (!press.moved && (point - press.start).length() <= slop) return
        val t = press.target
        val initial = press.layout
        val game = current()
        if (t.action in lifeActions && !press.moved) {
            val next = initial.hit(point)
            if (next.id == t.id && next.action == t.action) return
        }
        press.moved = true
        when (t.action) {
            Action.ADD,
            Action.REMOVE,
            Action.DIVIDER -> {
                val snapped = initial.board.drag(t.extra, point)
                if (snapped != game.angles) {
                    change(game.copy(angles = snapped))
                    tick()
                }
            }
            Action.ROTATE -> {
                val i = initial.game.players.indexOfFirst { it.id == t.id }
                val pivot = initial.seats[i].number
                if ((point - pivot).length() < 14f) return
                val angle =
                    initial.seats[i].rotation + (point - pivot).angle() -
                        (press.start - pivot).angle()
                val snapped = ((angle / 15f).roundToInt() * 15).mod(360)
                if (snapped != game.players[i].rotation) {
                    change(game.update(t.id) { it.copy(rotation = snapped) })
                    tick()
                }
            }
            Action.CROWN -> {
                ghost = point
                crown = t.extra
            }
            Action.NUMBER,
            Action.COUNTERS,
            Action.COMMANDERS,
            Action.MORE,
            Action.LESS ->
                if (!game.playing) {
                    val seat = initial.seats[initial.game.players.indexOfFirst { it.id == t.id }]
                    val delta = (point - press.start).rotate(-seat.rotation)
                    val number = t.action == Action.NUMBER
                    val old = if (number) seat.numberShift else seat.toolsShift
                    val next = Shift(old.x + delta.x, old.y + delta.y)
                    change(
                        game.update(t.id) {
                            if (number) it.copy(number = next) else it.copy(tools = next)
                        }
                    )
                }
            else -> Unit
        }
        invalidate()
    }

    private fun up(id: Int, point: Pt, cancelled: Boolean) {
        val press = presses.remove(id) ?: return
        press.timer?.let(::removeCallbacks)
        val t = press.target
        if (!cancelled && !press.held) {
            if (!press.moved) activate(t)
            else if (t.action == Action.CROWN) {
                val board = press.layout.board
                if (
                    point.x in 0f..board.width &&
                        point.y in 0f..board.height &&
                        (point - board.center).length() > press.layout.hub.radius
                ) {
                    val target = press.layout.game.players[board.hit(point)]
                    show(Panel.Damage(t.extra, target.id))
                }
            }
        }
        ghost = null
        crown = null
        invalidate()
    }

    private fun cancelTouches() {
        presses.values.forEach { it.timer?.let(::removeCallbacks) }
        presses.clear()
        ghost = null
        crown = null
        invalidate()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus) cancelTouches()
    }

    override fun onDetachedFromWindow() {
        cancelTouches()
        clearDelta.values.forEach(::removeCallbacks)
        clearDelta.clear()
        deltas.clear()
        super.onDetachedFromWindow()
    }

    override fun dispatchHoverEvent(event: MotionEvent) =
        accessibility.dispatchHoverEvent(event) || super.dispatchHoverEvent(event)

    override fun dispatchKeyEvent(event: KeyEvent) =
        accessibility.dispatchKeyEvent(event) || super.dispatchKeyEvent(event)

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (blocked) return false
        fun point(i: Int) = Pt(event.getX(i) / density, event.getY(i) / density)
        val i = event.actionIndex
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN,
            MotionEvent.ACTION_POINTER_DOWN -> down(event.getPointerId(i), point(i))
            MotionEvent.ACTION_MOVE ->
                for (j in 0 until event.pointerCount) presses[event.getPointerId(j)]?.let {
                    move(it, point(j))
                }
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_POINTER_UP ->
                up(event.getPointerId(i), point(i), event.flags and MotionEvent.FLAG_CANCELED != 0)
            MotionEvent.ACTION_CANCEL -> cancelTouches()
        }
        return true
    }

    private companion object {
        val lifeActions = setOf(Action.UP, Action.DOWN)
    }
}
