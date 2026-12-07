package dev.boomgar.lifetap

import android.animation.ValueAnimator
import android.view.View
import dev.boomgar.lifetap.LifeTapTheme.Roll
import dev.boomgar.lifetap.model.Game
import dev.boomgar.lifetap.model.rollDistinct
import kotlin.math.abs

internal data class RollFrame(val values: Map<Int, Int>, val winner: Int?)

/** Only the final rolls belong in the save. Reopening an existing game never rolls again. */
internal class TableMotion(private val host: View, initial: Game, private val changed: () -> Unit) {
    private var seenRoll = initial.openingRollNumber
    private var result: RollFrame? = null
    private var step = 0
    var roll: RollFrame? = null
        private set

    var menuOpen = false
        private set

    var progress = 0f
        private set

    private var animator: ValueAnimator? = null

    fun sync(game: Game) {
        if (!game.playing) {
            reset()
            return
        }
        if (game.openingRollNumber == seenRoll) return
        seenRoll = game.openingRollNumber
        val winner = game.openingWinnerId ?: return
        reset()
        result = RollFrame(game.openingRoll, winner)
        step = 0
        if (ValueAnimator.areAnimatorsEnabled()) {
            cycle()
            changed()
        } else reveal()
    }

    private val advance = Runnable { cycle() }
    private val hide = Runnable { reset() }

    private fun cycle() {
        val final = result ?: return
        if (step >= Roll.frames) {
            reveal()
            return
        }
        roll = RollFrame(rollDistinct(final.values.keys.toList()), null)
        host.invalidate()
        host.postDelayed(advance, Roll.firstFrameMs + Roll.slowdownMs * step++)
    }

    private fun reveal() {
        host.removeCallbacks(advance)
        roll = result
        changed()
        host.postDelayed(hide, Roll.resultMs)
    }

    fun advanceRoll() {
        if (roll?.winner == null && result != null) reveal() else reset()
    }

    fun menu(open: Boolean) {
        animator?.cancel()
        menuOpen = open
        val end = if (open) 1f else 0f
        if (!ValueAnimator.areAnimatorsEnabled() || progress == end) {
            progress = end
            changed()
            return
        }
        animator =
            ValueAnimator.ofFloat(progress, end).apply {
                duration = (LifeTapTheme.Dial.durationMs * abs(end - progress)).toLong()
                addUpdateListener {
                    progress = it.animatedValue as Float
                    if (progress == end) changed() else host.invalidate()
                }
                start()
            }
        changed()
    }

    fun reset() {
        if (result == null && !menuOpen && progress == 0f && animator == null) return
        animator?.cancel()
        animator = null
        host.removeCallbacks(advance)
        host.removeCallbacks(hide)
        result = null
        roll = null
        progress = 0f
        menuOpen = false
        changed()
    }
}
