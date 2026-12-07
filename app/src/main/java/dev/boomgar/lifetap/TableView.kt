package dev.boomgar.lifetap

import android.content.Context
import android.graphics.Canvas
import android.view.*
import androidx.activity.OnBackPressedCallback
import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.core.graphics.withScale
import androidx.core.view.ViewCompat
import dev.boomgar.lifetap.geometry.*
import dev.boomgar.lifetap.model.*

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
    private val motion = TableMotion(this, current(), ::motionChanged)
    private var blocked = false
    private var ghost: Pt? = null
    private var crown: Int? = null
    private val commands = TableCommands(current, change, show, ::tick, ::showDelta)
    private val accessibility = TableAccessibility(this, density, ::scene, motion, ::activate)
    private val back =
        object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                if (motion.roll != null) motion.advanceRoll() else motion.menu(false)
            }
        }

    private fun motionChanged() {
        back.isEnabled = motion.menuOpen || motion.roll != null
        accessibility.invalidateRoot()
        invalidate()
    }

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
        motion.sync(game)
        if (cached?.game != game) {
            accessibility.invalidateRoot()
        }
        invalidate()
    }

    private fun scene(): TableLayout {
        val game = current()
        return cached?.takeIf { it.game == game && it.menuProgress == motion.progress }
            ?: TableLayout(
                    game,
                    width.coerceAtLeast(1) / density,
                    height.coerceAtLeast(1) / density,
                    cached,
                    motion.progress,
                )
                .also { cached = it }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        cached = null
        cancelTouches()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.withScale(density, density) {
            painter.draw(canvas, scene(), ghost, crown, deltas, motion.roll)
        }
    }

    private fun tick() {
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    private fun showDelta(id: Int, delta: Int) {
        deltas[id] = (deltas[id] ?: 0) + delta
        clearDelta.remove(id)?.let(::removeCallbacks)
        val clear = Runnable {
            deltas.remove(id)
            clearDelta.remove(id)
            invalidate()
        }
        clearDelta[id] = clear
        postDelayed(clear, 1300)
        invalidate()
    }

    private fun activate(t: Target, held: Boolean = false) {
        if (blocked) return
        when {
            motion.roll != null -> motion.advanceRoll()
            t.action == Action.HUB && current().playing -> motion.menu(!motion.menuOpen)
            t.action == Action.RESTART && motion.menuOpen -> {
                motion.menu(false)
                commands.activate(t)
            }
            motion.menuOpen || motion.progress > 0f -> Unit
            else -> {
                commands.activate(t, held)
                motion.sync(current())
            }
        }
    }

    private fun down(id: Int, point: Pt) {
        if (motion.roll != null) {
            motion.advanceRoll()
            return
        }
        val layout = scene()
        val hit = layout.hit(point)
        // Tapping outside dismisses the wheel without changing the underlying game.
        val t =
            when {
                motion.menuOpen && (point - layout.board.center).length() > layout.menuRadius ->
                    layout.hub
                !motion.menuOpen && motion.progress > 0f && hit.action != Action.HUB -> return
                else -> hit
            }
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
                        commands.activate(t, held = true)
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
        if (t.action in lifeActions && !press.moved) {
            val next = initial.hit(point)
            if (next.id == t.id && next.action == t.action) return
        }
        press.moved = true
        if (t.action == Action.CROWN) {
            ghost = point
            crown = t.commander
        } else commands.arrange(initial, t, press.start, point)
        invalidate()
    }

    private fun up(id: Int, point: Pt, cancelled: Boolean) {
        val press = presses.remove(id) ?: return
        press.timer?.let(::removeCallbacks)
        val t = press.target
        // Fast drags can end between frames. Process the release position before a
        // divider button can be mistaken for a tap that adds or removes a seat.
        if (!cancelled && t.action in draggable) move(press, point)
        if (!cancelled && !press.held) {
            if (!press.moved) activate(t)
            else if (t.action == Action.CROWN) commands.drop(press.layout, t.commander, point)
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

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        findViewTreeOnBackPressedDispatcherOwner()?.onBackPressedDispatcher?.addCallback(back)
    }

    override fun onDetachedFromWindow() {
        back.remove()
        motion.reset()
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
        val draggable =
            setOf(Action.ADD, Action.REMOVE, Action.DIVIDER, Action.ROTATE, Action.CROWN)
        val lifeActions = setOf(Action.UP, Action.DOWN)
    }
}
