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
    private val wheel = motion.wheel
    private var blocked = false
    private val damage = motion.damage
    private val commands = TableCommands(current, change, show, ::tick, ::showDelta)
    private val accessibility = TableAccessibility(this, density, ::scene, motion, ::activate)
    var onPreferencesChange: (TablePreferences) -> Unit = {}
    var preferences = TablePreferences()
        set(value) {
            if (field == value) return
            field = value
            accessibility.invalidateRoot()
            invalidate()
        }
    var onThemeChange: (TableTheme) -> Unit = {}
    var theme: TableTheme = LifeTapTheme.default
        set(value) {
            if (field == value) return
            field = value
            accessibility.invalidateRoot()
            invalidate()
        }

    private val back =
        object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                cancelTouches()
                if (damage.active) damage.close() else wheel.back()
            }
        }

    private fun motionChanged() {
        back.isEnabled = wheel.open || damage.active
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
        return cached?.takeIf {
            it.game == game &&
                it.theme == theme &&
                it.preferences == preferences &&
                it.menuProgress == wheel.progress &&
                it.outer == wheel.outer &&
                it.outerProgress == wheel.outerProgress &&
                it.dieResult == wheel.dieResult &&
                it.counterMenu == wheel.counterMenu &&
                it.damageCommander == damage.commander &&
                it.damageProgress == damage.progress
        }
            ?: TableLayout(
                    game,
                    width.coerceAtLeast(1) / density,
                    height.coerceAtLeast(1) / density,
                    cached,
                    wheel.progress,
                    wheel.outer,
                    wheel.outerProgress,
                    wheel.dieResult,
                    damage.commander,
                    damage.progress,
                    wheel.counterMenu,
                    theme,
                    preferences,
                )
                .also { cached = it }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        cached = null
        cancelTouches()
    }

    // The board fills the window. Android reports each physical corner in pixels,
    // while the painter uses dp and expects x/y pairs clockwise from top left.
    private var lastInsets: WindowInsets? = null
    private val corners = FloatArray(8)

    private fun screenCorners(): FloatArray? {
        val insets = rootWindowInsets ?: return null
        if (insets !== lastInsets) {
            lastInsets = insets
            val positions =
                intArrayOf(
                    RoundedCorner.POSITION_TOP_LEFT,
                    RoundedCorner.POSITION_TOP_RIGHT,
                    RoundedCorner.POSITION_BOTTOM_RIGHT,
                    RoundedCorner.POSITION_BOTTOM_LEFT,
                )
            positions.forEachIndexed { i, position ->
                val radius = (insets.getRoundedCorner(position)?.radius ?: 0) / density
                corners[2 * i] = radius
                corners[2 * i + 1] = radius
            }
        }
        return corners
    }

    override fun onDraw(canvas: Canvas) {
        canvas.withScale(density, density) {
            painter.draw(
                canvas,
                scene(),
                deltas,
                motion.roll,
                if (motion.roll?.winner != null || damage.commander != null) screenCorners()
                else null,
            )
        }
    }

    private fun tick() {
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    private fun clearDeltas() {
        clearDelta.values.forEach(::removeCallbacks)
        clearDelta.clear()
        deltas.clear()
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

    private fun advanceRoll() {
        if (motion.roll?.winner == null) motion.reveal()
        else {
            val dismissed = current().dismissOpeningRoll()
            change(dismissed)
            motion.sync(dismissed)
        }
    }

    private fun activate(t: Target, held: Boolean = false) {
        if (blocked) return
        if (motion.roll != null) {
            advanceRoll()
            return
        }
        if (!wheel.enabled(t.action) || !scene().interactive(t)) return
        if (damage.commander != null && !damage.active) return
        if (t.action in lifeActions && t.commander != (damage.commander ?: -1)) return
        when {
            t.action == Action.CROWN && damage.active -> damage.close()
            t.action == Action.CROWN && !held -> {
                clearDeltas()
                damage.open(t.commander)
                tick()
            }
            t.action == Action.COUNTERS -> wheel.counters(CounterMenu(t.id))
            t.action == Action.COUNTER_VALUE -> wheel.counters(CounterMenu(t.id, key = t.key))
            t.action == Action.DAMAGE_TOTAL ->
                wheel.counters(CounterMenu(t.id, commander = t.commander))
            t.action == Action.COUNTER_CUSTOM -> wheel.name(CounterName())
            t.action == Action.COUNTER_CHAR -> wheel.name(wheel.counterMenu?.name?.select(t.key))
            t.action == Action.COUNTER_CANCEL -> wheel.back()
            t.action in counterSteps ||
                t.action == Action.COUNTER_PICK ||
                t.action == Action.COUNTER_SAVE -> {
                commands.activate(t, held)
                if (t.action !in counterSteps || scene().counterDial?.value == 0) wheel.close()
            }
            t.action == Action.HUB && wheel.standalone && wheel.outer == Action.PREFERENCES ->
                wheel.back()
            t.action == Action.HUB && wheel.standalone -> wheel.close()
            t.action == Action.HUB && current().playing -> wheel.toggle()
            t.action == Action.HUB && held -> {
                wheel.setupThemes()
                tick()
            }
            commands.needsDisableConfirmation(t) -> wheel.confirmDisable()
            t.action == Action.CONFIRM_DISABLE -> {
                commands.activate(t)
                wheel.close()
            }
            t.action == Action.BACKGROUND && wheel.visible -> {
                val dial = scene().counterDial
                if (dial == null || (t.at - dial.center).length() > dial.radius) wheel.close()
            }
            t.action == Action.CANCEL -> wheel.back()
            t.action in TableLayout.branches -> wheel.select(t.action)
            t.action == Action.TOGGLE_ROTATION || t.action == Action.TOGGLE_FIRST_ROLL -> {
                preferences =
                    if (t.action == Action.TOGGLE_ROTATION)
                        preferences.copy(rotateCommanderTotals = !preferences.rotateCommanderTotals)
                    else preferences.copy(rollForFirst = !preferences.rollForFirst)
                onPreferencesChange(preferences)
                tick()
            }
            t.action == Action.PICK_THEME -> {
                val selected = LifeTapTheme.themes.first { it.id == t.key }
                if (selected != theme) {
                    theme = selected
                    onThemeChange(selected)
                    tick()
                }
            }
            t.action == Action.ROLL_DIE -> {
                wheel.roll(t.sides)
                tick()
            }
            else -> {
                if (t.action == Action.CONFIRM || t.action == Action.EDIT_LAYOUT) {
                    // Restart can go straight to play without an opening animation.
                    clearDeltas()
                    wheel.reset()
                }
                commands.activate(t, held, preferences.rollForFirst)
                motion.sync(current())
            }
        }
    }

    private fun down(id: Int, point: Pt) {
        if (damage.commander != null && !damage.active) return
        val layout = scene()
        // Wait for release so dragging or cancelling a touch cannot dismiss the roll.
        // Consume outside taps so closing either ring cannot change the game.
        val t =
            if (motion.roll != null) layout.hub
            else if (wheel.visible && (point - layout.board.center).length() > layout.outerRadius)
                Target(Action.BACKGROUND, point, 0f)
            else layout.hit(point)
        if (!wheel.enabled(t.action) || !layout.interactive(t)) return
        if (
            presses.isNotEmpty() &&
                (!layout.game.playing ||
                    t.action !in lifeActions ||
                    presses.values.any { it.target.action !in lifeActions })
        )
            return
        val press = Press(point, layout, t)
        presses[id] = press
        if (layout.canHold(t)) {
            val task =
                object : Runnable {
                    override fun run() {
                        if (presses[id] !== press || press.moved || blocked) return
                        press.held = true
                        activate(t, held = true)
                        if (
                            t.action in repeatable &&
                                presses[id] === press &&
                                wheel.enabled(t.action)
                        )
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
        if (t.action in repeatable && !press.moved) {
            val next = initial.hit(point)
            if (next.id == t.id && next.action == t.action) return
        }
        press.moved = true
        commands.arrange(initial, t, press.start, point)
        invalidate()
    }

    private fun up(id: Int, point: Pt, cancelled: Boolean) {
        val press = presses.remove(id) ?: return
        press.timer?.let(::removeCallbacks)
        val t = press.target
        // Fast drags can end between frames. Process the release position before a
        // divider button can be mistaken for a tap that adds or removes a seat.
        if (!cancelled && (t.action in draggable || wheel.visible || motion.roll != null))
            move(press, point)
        if (
            (t.action == Action.CONFIRM ||
                t.action == Action.EDIT_LAYOUT ||
                t.action == Action.CONFIRM_DISABLE) && scene().hit(point).action != t.action
        )
            return
        if (!cancelled && !press.held && !press.moved) activate(t)
        invalidate()
    }

    private fun cancelTouches() {
        presses.values.forEach { it.timer?.let(::removeCallbacks) }
        presses.clear()
        invalidate()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus) cancelTouches()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        motion.sync(current())
        findViewTreeOnBackPressedDispatcherOwner()?.onBackPressedDispatcher?.addCallback(back)
    }

    override fun onDetachedFromWindow() {
        back.remove()
        motion.reset()
        cancelTouches()
        clearDeltas()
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
        val counterSteps = setOf(Action.COUNTER_UP, Action.COUNTER_DOWN)
        val repeatable = lifeActions + counterSteps
    }
}
