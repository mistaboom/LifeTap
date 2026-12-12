package dev.boomgar.lifetap

import android.animation.ValueAnimator
import android.view.View
import kotlin.math.abs

/**
 * The two rings share one animation timeline. Depth 0 is the table, 1 is the inner wheel and 2 is
 * the outer ring. Reversing direction always starts at the visible depth.
 */
internal class RadialMenu(private val host: View, private val changed: () -> Unit) {
    private var animator: ValueAnimator? = null
    private var depth = 0f
    private var destination = 0f
    // Setup and counter actions open directly, without a table menu to return to.
    var standalone = false
        private set

    val progress
        get() = if (standalone) 0f else depth.coerceAtMost(1f)

    val outerProgress
        get() = if (standalone) depth else (depth - 1f).coerceAtLeast(0f)

    val open
        get() = destination > 0f

    val visible
        get() = open || depth > 0f

    var outer: Action? = null
        private set

    var counterMenu: CounterMenu? = null
        private set

    fun counters(menu: CounterMenu) {
        counterMenu = menu
        openDirectly(Action.COUNTERS)
    }

    fun name(draft: CounterName?) {
        counterMenu = counterMenu?.copy(name = draft)
        changed()
    }

    var dieResult: DieResult? = null
        private set

    /** Keep the selected icon bright. Only its own branch can accept input. */
    fun enabled(action: Action): Boolean =
        when (action) {
            Action.HUB,
            Action.BACKGROUND -> true
            in counterActions -> counterMenu != null && open && depth == 1f
            Action.TOGGLE_ROTATION,
            Action.TOGGLE_FIRST_ROLL -> expanded(Action.PREFERENCES)
            in TableLayout.branches ->
                if (standalone)
                    action == Action.PREFERENCES &&
                        (expanded(Action.THEMES) || expanded(Action.PREFERENCES))
                else open && (outer == null || action == outer && destination == 2f)
            Action.PICK_THEME -> expanded(Action.THEMES)
            Action.CONFIRM -> expanded(Action.RESTART)
            Action.CONFIRM_DISABLE -> expanded(Action.DISABLE)
            Action.EDIT_LAYOUT -> expanded(Action.PENCIL)
            Action.ROLL_DIE -> expanded(Action.DICE)
            Action.CANCEL ->
                expanded(Action.RESTART) || expanded(Action.PENCIL) || expanded(Action.DISABLE)
            else -> !visible
        }

    // A moving confirmation must not accept a tap meant for a different control.
    private fun expanded(action: Action) =
        outer == action && open && depth == destination && outerProgress == 1f

    fun confirmDisable() = openDirectly(Action.DISABLE)

    fun setupThemes() = openDirectly(Action.THEMES)

    private fun openDirectly(action: Action) {
        standalone = true
        outer = action
        animateTo(1f)
    }

    fun select(action: Action) {
        if (!enabled(action)) return
        if (outer == action) back()
        else if (standalone) openDirectly(action)
        else {
            outer = action
            animateTo(2f)
        }
    }

    fun roll(sides: Int) {
        if (!expanded(Action.DICE)) return
        dieResult = DieResult(sides, Dice.roll(sides))
        changed()
    }

    fun toggle() {
        if (open) back() else animateTo(1f)
    }

    fun back() {
        val draft = counterMenu?.name
        when {
            draft != null -> name(draft.back())
            standalone && outer == Action.PREFERENCES -> setupThemes()
            else -> animateTo(if (destination == 2f) 1f else 0f)
        }
    }

    fun close() = animateTo(0f)

    fun reset() {
        if (!visible && outer == null) return
        animator?.cancel()
        animator = null
        destination = 0f
        frame(0f)
    }

    private fun frame(value: Float) {
        depth = value
        val base = if (standalone) 0f else 1f
        if (depth <= base && destination <= base) {
            standalone = false
            counterMenu = null
            outer = null
            dieResult = null
        }
        if (depth == destination) changed() else host.invalidate()
    }

    private fun animateTo(end: Float) {
        animator?.cancel()
        destination = end
        if (!ValueAnimator.areAnimatorsEnabled() || depth == end) {
            frame(end)
            return
        }
        animator =
            ValueAnimator.ofFloat(depth, end).apply {
                duration = (LifeTapTheme.Dial.durationMs * abs(end - depth)).toLong()
                addUpdateListener { frame(it.animatedValue as Float) }
                start()
            }
        changed()
    }
}
