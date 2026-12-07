package dev.boomgar.lifetap

import android.animation.ValueAnimator
import android.view.View

/** Selection and animation are temporary. The game stores life and damage totals. */
internal class CommanderMode(private val host: View, private val changed: () -> Unit) {
    private var animator: ValueAnimator? = null
    var commander: Int? = null
        private set

    var progress = 0f
        private set

    var active = false
        private set

    fun open(id: Int) {
        commander = id
        animate(true)
    }

    fun close() {
        if (active) animate(false)
    }

    private fun animate(open: Boolean) {
        animator?.cancel()
        active = open
        val end = if (open) 1f else 0f
        if (!ValueAnimator.areAnimatorsEnabled() || progress == end) {
            frame(end)
            return
        }
        animator =
            ValueAnimator.ofFloat(progress, end).apply {
                duration = (LifeTapTheme.Dial.durationMs * kotlin.math.abs(end - progress)).toLong()
                addUpdateListener { frame(it.animatedValue as Float) }
                start()
            }
        changed()
    }

    private fun frame(fraction: Float) {
        progress = fraction
        if (!active && fraction == 0f) commander = null
        if (fraction == 0f || fraction == 1f) changed() else host.invalidate()
    }

    fun reset() {
        if (commander == null) return
        animator?.cancel()
        animator = null
        active = false
        frame(0f)
    }
}
