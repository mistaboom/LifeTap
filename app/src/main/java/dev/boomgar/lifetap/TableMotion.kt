package dev.boomgar.lifetap

import android.animation.ValueAnimator
import android.view.View
import dev.boomgar.lifetap.LifeTapTheme.Roll
import dev.boomgar.lifetap.model.Game
import dev.boomgar.lifetap.model.rollDistinct

internal data class RollFrame(val values: Map<Int, Int>, val winner: Int?)

/** Only the final rolls belong in the save. Reopening an existing game never rolls again. */
internal class TableMotion(private val host: View, initial: Game, private val changed: () -> Unit) {
    private var seenRoll = initial.openingRollNumber
    private var result: RollFrame? = null
    private var step = 0
    var roll: RollFrame? = null
        private set

    val wheel = RadialMenu(host, changed)
    val damage = CommanderMode(host, changed)

    fun sync(game: Game) {
        if (!game.playing) {
            if (wheel.outer != Action.DISABLE && wheel.counterMenu == null) reset()
            return
        }
        if (!game.showOpeningRoll) {
            if (result != null) reset()
            return
        }
        val restored = game.openingRollNumber == seenRoll
        if (restored && result != null) return
        seenRoll = game.openingRollNumber
        val winner = game.openingWinnerId ?: return
        reset()
        result = RollFrame(game.openingRoll, winner)
        // A restored table shows the saved result immediately, even after process death.
        if (restored) {
            reveal()
            return
        }
        step = 0
        if (ValueAnimator.areAnimatorsEnabled()) {
            cycle()
            changed()
        } else reveal()
    }

    private val advance = Runnable { cycle() }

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

    fun reveal() {
        host.removeCallbacks(advance)
        roll = result
        changed()
    }

    fun reset() {
        wheel.reset()
        damage.reset()
        if (result == null) return
        host.removeCallbacks(advance)
        result = null
        roll = null
        changed()
    }
}
