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

private val wheelActions =
    setOf(
        Action.HUB,
        Action.RESTART,
        Action.DICE,
        Action.MENU,
        Action.PENCIL,
        Action.ROLL_DIE,
        Action.CONFIRM,
        Action.CONFIRM_DISABLE,
        Action.CANCEL,
        Action.EDIT_LAYOUT,
    )

// A focused menu button must never turn into Confirm when a ring changes the target list.
// Leave the low IDs for seat controls and give each wheel action and die a separate ID.
internal fun Target.virtualId(index: Int): Int =
    if (action in wheelActions) 1024 + action.ordinal * 128 + sides else index

private fun TableLayout.virtualTarget(id: Int): Target? {
    val index = targets.indices.firstOrNull { targets[it].virtualId(it) == id } ?: return null
    return targets[index]
}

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
            motion.wheel.visible -> t.action in wheelActions
            else -> true
        }

    override fun getVirtualViewAt(x: Float, y: Float): Int {
        val layout = scene()
        val hit = if (motion.roll != null) layout.hub else layout.hit(Pt(x / density, y / density))
        if (!visible(hit)) return INVALID_ID
        val index = layout.targets.indexOf(hit)
        return if (index >= 0) hit.virtualId(index) else INVALID_ID
    }

    override fun getVisibleVirtualViews(ids: MutableList<Int>) {
        scene().targets.forEachIndexed { index, t -> if (visible(t)) ids.add(t.virtualId(index)) }
    }

    override fun onPopulateNodeForVirtualView(id: Int, node: AccessibilityNodeInfoCompat) {
        val layout = scene()
        val t = layout.virtualTarget(id)
        if (t == null) {
            node.contentDescription = "Unavailable"
            setBoundsInScreenFromBoundsInParent(node, Rect(0, 0, 1, 1))
            return
        }
        val game = layout.game
        val source = layout.damageSource
        val damage = layout.commanders[source?.commander]?.commander?.damage?.get(t.id) ?: 0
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
                            motion.wheel.outer == Action.DISABLE -> "Cancel commander removal"
                            motion.wheel.outer != null -> "Back to table menu"
                            motion.wheel.open -> "Close table menu"
                            game.playing -> "Open table menu"
                            else -> "Start game"
                        }
                    Action.DISABLE -> "Remove all commanders"
                    Action.CONFIRM_DISABLE -> "Confirm removal of all commanders, damage and tax"
                    Action.DICE -> "Dice"
                    Action.MENU -> "Menu, coming soon"
                    Action.PENCIL -> "Edit layout"
                    Action.RESTART -> "Restart game"
                    Action.CONFIRM -> "Confirm restart. Reset the game and roll for first player"
                    Action.CANCEL -> "Cancel"
                    Action.EDIT_LAYOUT ->
                        "Confirm edit layout. Reset game progress and roll again on Start"
                    Action.ROLL_DIE ->
                        layout.dieResult
                            ?.takeIf { it.sides == t.sides }
                            ?.value
                            ?.let {
                                "D${t.sides}, rolled $it. Tap to roll again"
                            } ?: "Roll D${t.sides}"
                    Action.ADD -> "Add a player"
                    Action.REMOVE -> "Remove last player, " + game.label(game.players.last().id)
                    Action.DIVIDER -> "Divider"
                    Action.PRESET_UP -> "Next starting life for everyone"
                    Action.PRESET_DOWN -> "Previous starting life for everyone"
                    Action.ROTATE -> "Rotate 45 degrees"
                    Action.MORE ->
                        if (layout.atCommanderLimit(t)) "Two commanders, maximum reached"
                        else "Add commander"
                    Action.LESS ->
                        if (p?.commanders?.size == 1) "Remove all commanders"
                        else "Remove commander"
                    Action.COMMANDERS ->
                        when {
                            layout.atCommanderLimit(t) -> "Two commanders"
                            p?.commanders?.size == 1 -> "Remove all commanders"
                            p?.commanders?.isEmpty() == true -> "Enable commanders for everyone"
                            else -> "Commanders"
                        }
                    Action.CROWN ->
                        if (source != null) "Finish commander damage"
                        else "Commander ${t.caption}. Tap to deal damage. Hold for tax and details."
                    Action.DAMAGE_TOTAL -> {
                        val from = layout.commanders.getValue(t.commander)
                        val amount = from.commander.damage[t.id] ?: 0
                        val partner = if (from.owner.commanders.size > 1) " ${from.number}" else ""
                        "$amount damage from ${game.label(from.owner.id)}, commander$partner"
                    }
                    Action.COUNTERS -> "Counters " + t.caption
                    Action.UP ->
                        if (source == null) "Gain one. Hold for ten."
                        else
                            "$damage damage from this commander. Restore one life and remove one damage. Hold for ten."
                    Action.DOWN ->
                        if (source == null) "Lose one. Hold for ten."
                        else
                            "$damage damage from this commander. Deal one damage and subtract one life. Hold for ten."
                }
        val readOnly = layout.readOnly(t)
        node.className = if (readOnly) "android.widget.TextView" else "android.widget.Button"
        node.isEnabled =
            motion.wheel.enabled(t.action) &&
                !(t.action == Action.MORE && layout.atCommanderLimit(t))
        node.isSelected = t.action == motion.wheel.outer || t == source
        node.isClickable = node.isEnabled && !readOnly
        if (node.isClickable) node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK)
        if (motion.roll != null || t.action == Action.ROLL_DIE)
            node.liveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        if (
            t.action == Action.UP ||
                t.action == Action.DOWN ||
                (t.action == Action.CROWN && source == null)
        ) {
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
        val t = scene().virtualTarget(id) ?: return false
        if (
            action != AccessibilityNodeInfo.ACTION_CLICK &&
                action != AccessibilityNodeInfo.ACTION_LONG_CLICK
        )
            return false
        if (!visible(t) || !motion.wheel.enabled(t.action) || !scene().interactive(t)) return false
        activate(t, action == AccessibilityNodeInfo.ACTION_LONG_CLICK)
        sendEventForVirtualView(id, AccessibilityEvent.TYPE_VIEW_CLICKED)
        return true
    }
}
