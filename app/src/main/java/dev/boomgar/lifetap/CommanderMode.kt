package dev.boomgar.lifetap

import android.animation.ValueAnimator
import android.view.View

/**
 * Only damage and life are saved. Facing, partner pages and the bridge animation belong to the
 * view.
 */
internal class CommanderMode(private val host: View, private val changed: () -> Unit) {
    private var animator: ValueAnimator? = null
    var commander: Int? = null
        private set

    var progress = 0f
        private set

    var active = false
        private set

    var offsets: Map<Int, Int> = emptyMap()
        private set

    fun nextPair(id: Int, count: Int) {
        if (count <= 2) return
        val next = (offsets[id] ?: 0) + 2
        offsets = offsets + (id to if (next >= count) 0 else next)
        changed()
    }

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
        if (commander == null && offsets.isEmpty()) return
        animator?.cancel()
        animator = null
        active = false
        offsets = emptyMap()
        frame(0f)
    }
}
