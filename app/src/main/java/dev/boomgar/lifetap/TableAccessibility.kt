package dev.boomgar.lifetap

import android.graphics.Rect
import android.os.Bundle
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.customview.widget.ExploreByTouchHelper
import dev.boomgar.lifetap.geometry.Pt
import kotlin.math.roundToInt

/** Expose the same seat actions to TalkBack as virtual buttons on the canvas. */
internal class TableAccessibility(
    host: View,
    private val density: Float,
    private val scene: () -> TableLayout,
    private val motion: TableMotion,
    private val activate: (Target, Boolean) -> Unit,
) : ExploreByTouchHelper(host) {
    private fun visible(t: Target) =
        when {
            motion.roll != null -> t.action == Action.HUB
            motion.menuOpen ->
                t.action in setOf(Action.HUB, Action.RESTART, Action.DICE, Action.MENU)
            else -> true
        }

    override fun getVirtualViewAt(x: Float, y: Float): Int {
        val layout = scene()
        val hit = if (motion.roll != null) layout.hub else layout.hit(Pt(x / density, y / density))
        if (!visible(hit)) return INVALID_ID
        return layout.targets
            .indexOfFirst {
                it.action == hit.action &&
                    it.id == hit.id &&
                    it.ray == hit.ray &&
                    it.commander == hit.commander
            }
            .takeIf { it >= 0 } ?: INVALID_ID
    }

    override fun getVisibleVirtualViews(ids: MutableList<Int>) {
        scene().targets.forEachIndexed { index, t -> if (visible(t)) ids.add(index) }
    }

    override fun onPopulateNodeForVirtualView(id: Int, node: AccessibilityNodeInfoCompat) {
        val layout = scene()
        val t = layout.targets.getOrNull(id)
        if (t == null) {
            node.contentDescription = "Unavailable"
            setBoundsInScreenFromBoundsInParent(node, Rect(0, 0, 1, 1))
            return
        }
        val game = layout.game
        val p = game.players.find { it.id == t.id }
        val prefix = if (p == null) "" else game.label(t.id) + ", " + p.life + " life. "
        node.contentDescription =
            prefix +
                when (t.action) {
                    Action.BACKGROUND -> ""
                    Action.HUB ->
                        when {
                            motion.roll != null ->
                                motion.roll?.winner?.let {
                                    game.label(it) + " goes first. Tap to play."
                                } ?: "Rolling for first player. Tap to reveal."
                            motion.menuOpen -> "Close table menu"
                            game.playing -> "Open table menu"
                            else -> "Start game"
                        }
                    Action.DICE -> "Dice, coming soon"
                    Action.MENU -> "Menu, coming soon"
                    Action.RESTART -> "Restart or edit layout"
                    Action.ADD -> "Insert player at divider " + (t.ray + 1)
                    Action.REMOVE -> "Remove " + game.label(game.players[t.ray].id)
                    Action.DIVIDER -> "Divider"
                    Action.PRESET_UP -> "Next starting life for everyone"
                    Action.PRESET_DOWN -> "Previous starting life for everyone"
                    Action.ROTATE -> "Rotate 45 degrees"
                    Action.MORE -> "Add commander"
                    Action.LESS -> "Remove commander"
                    Action.COMMANDERS -> "Commanders"
                    Action.CROWN -> "Commander " + t.caption
                    Action.COUNTERS -> "Counters " + t.caption
                    Action.UP -> "Gain one. Hold for ten."
                    Action.DOWN -> "Lose one. Hold for ten."
                }
        node.className = "android.widget.Button"
        node.isEnabled = t.action != Action.DICE && t.action != Action.MENU
        node.isClickable = node.isEnabled
        if (node.isEnabled) node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK)
        if (motion.roll != null) node.liveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        if (t.action == Action.UP || t.action == Action.DOWN) {
            node.isLongClickable = true
            node.addAction(AccessibilityNodeInfoCompat.ACTION_LONG_CLICK)
        }
        fun px(dp: Float) = (dp * density).roundToInt()
        setBoundsInScreenFromBoundsInParent(
            node,
            if (motion.roll != null) Rect(0, 0, px(layout.board.width), px(layout.board.height))
            else
                Rect(
                    px(t.at.x - t.halfWidth),
                    px(t.at.y - t.halfHeight),
                    px(t.at.x + t.halfWidth),
                    px(t.at.y + t.halfHeight),
                ),
        )
    }

    override fun onPerformActionForVirtualView(id: Int, action: Int, arguments: Bundle?): Boolean {
        val t = scene().targets.getOrNull(id) ?: return false
        if (
            action != AccessibilityNodeInfo.ACTION_CLICK &&
                action != AccessibilityNodeInfo.ACTION_LONG_CLICK
        )
            return false
        if (!visible(t) || t.action == Action.DICE || t.action == Action.MENU) return false
        activate(t, action == AccessibilityNodeInfo.ACTION_LONG_CLICK)
        sendEventForVirtualView(id, AccessibilityEvent.TYPE_VIEW_CLICKED)
        return true
    }
}
