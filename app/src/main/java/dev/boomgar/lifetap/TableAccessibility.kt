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
        Action.THEMES,
        Action.PICK_THEME,
        Action.PREFERENCES,
        Action.TOGGLE_ROTATION,
        Action.TOGGLE_FIRST_ROLL,
        Action.PENCIL,
        Action.ROLL_DIE,
        Action.CONFIRM,
        Action.CONFIRM_DISABLE,
        Action.CANCEL,
        Action.EDIT_LAYOUT,
    )

// A focused menu button must never turn into Confirm when a ring changes the target list.
// Leave the low IDs for seat controls. A letter group and the individual characters it
// reveals occupy the same wedges, so give the single ASCII characters their own IDs too.
internal fun Target.virtualId(index: Int): Int =
    when {
        action == Action.HUB && id >= 0 -> 8192
        action in counterActions -> {
            val item =
                if (action == Action.COUNTER_CHAR && key.length == 1 && key[0].code < 128)
                    128 + key[0].code
                else index
            8192 + action.ordinal * 256 + item
        }
        action == Action.PICK_THEME -> 1024 + action.ordinal * 128 + index
        action in wheelActions -> 1024 + action.ordinal * 128 + sides
        else -> index
    }

private fun CounterName.describe(choice: String): String =
    when {
        inGroup -> "Type $choice"
        choice == CounterName.DELETE -> "Delete last character"
        choice == CounterName.CASE ->
            if (uppercase) "Switch to lowercase" else "Switch to uppercase"
        choice == CounterName.SPACE -> "Insert space"
        choice == "123" -> "Choose a digit"
        choice == "#?!" -> "Choose punctuation"
        else -> "Choose a letter, " + choice.toList().joinToString(", ")
    }

private fun TableLayout.virtualTarget(id: Int): Target? {
    val index = targets.indices.firstOrNull { targets[it].virtualId(it) == id } ?: return null
    return targets[index]
}

private fun TableLayout.damageDescription(commander: Int, recipient: Int): String {
    val from = commanders.getValue(commander)
    val amount = from.commander.damage[recipient] ?: 0
    val partner = if (from.owner.commanders.size > 1) " ${from.number}" else ""
    return "$amount damage from ${theme.label(game, from.owner.id)}, commander$partner"
}

/** Expose the same seat actions to TalkBack as virtual buttons on the canvas. */
internal class TableAccessibility(
    host: View,
    private val density: Float,
    private val scene: () -> TableLayout,
    private val motion: TableMotion,
    private val activate: (Target, Boolean) -> Unit,
) : ExploreByTouchHelper(host) {
    private fun TableLayout.visible(t: Target) =
        when {
            motion.roll != null -> t.action == Action.HUB
            counterDial != null -> t.action == Action.HUB || t.action in counterActions
            motion.wheel.visible -> t.action in wheelActions
            else -> true
        }

    override fun getVirtualViewAt(x: Float, y: Float): Int {
        val layout = scene()
        val hit = if (motion.roll != null) layout.hub else layout.hit(Pt(x / density, y / density))
        if (!layout.visible(hit)) return INVALID_ID
        val index = layout.targets.indexOf(hit)
        return if (index >= 0) hit.virtualId(index) else INVALID_ID
    }

    override fun getVisibleVirtualViews(ids: MutableList<Int>) {
        val layout = scene()
        layout.targets.forEachIndexed { index, t ->
            if (layout.visible(t)) ids.add(t.virtualId(index))
        }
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
        val prefix =
            if (p == null) "" else layout.theme.label(game, t.id) + ", " + p.life + " life. "
        val dial = layout.counterDial
        val count = p?.counters?.get(t.key) ?: 0
        val adjustment =
            when {
                dial == null || !dial.menu.editing -> ""
                dial.menu.commander >= 0 ->
                    layout.damageDescription(dial.menu.commander, dial.menu.id) +
                        ". Correct damage only. Life stays unchanged"
                else -> "${dial.menu.key}, ${dial.value}"
            }
        node.contentDescription =
            prefix +
                when (t.action) {
                    Action.BACKGROUND -> ""
                    Action.HUB ->
                        when {
                            motion.roll != null ->
                                motion.roll?.winner?.let {
                                    layout.theme.label(game, it) + " goes first. Tap to play."
                                } ?: "Rolling for first player. Tap to reveal."
                            dial?.menu?.editing == true -> "$adjustment. Finish adjusting"
                            dial != null -> "Close counter picker"
                            motion.wheel.outer == Action.THEMES && !game.playing ->
                                "Close theme picker"
                            motion.wheel.outer == Action.PREFERENCES && !game.playing ->
                                "Back to theme picker"
                            motion.wheel.outer == Action.DISABLE -> "Cancel commander removal"
                            motion.wheel.outer != null -> "Back to table menu"
                            motion.wheel.open -> "Close table menu"
                            game.playing -> "Open table menu"
                            else -> "Start game. Hold for themes and preferences"
                        }
                    Action.DISABLE -> "Remove all commanders"
                    Action.CONFIRM_DISABLE -> "Confirm removal of all commanders, damage and tax"
                    Action.DICE -> "Dice"
                    Action.PREFERENCES -> "Preferences"
                    Action.TOGGLE_ROTATION -> "Rotate life totals toward the player dealing commander damage"
                    Action.TOGGLE_FIRST_ROLL -> "Roll for first player on start and restart"
                    Action.THEMES -> "Choose theme. Current theme, ${layout.theme.name}"
                    Action.PICK_THEME -> {
                        val sample = LifeTapTheme.byId(t.key)
                        if (sample.monochrome) "Blackout theme. White on black with lettered crowns"
                        else
                            sample.name +
                                " theme. Seat colors in order, " +
                                sample.palette.joinToString { it.label }
                    }
                    Action.PENCIL -> "Edit layout"
                    Action.RESTART -> "Restart game"
                    Action.CONFIRM ->
                        if (layout.preferences.rollForFirst)
                            "Confirm restart. Reset the game and roll for first player"
                        else "Confirm restart. Reset the game and start playing"
                    Action.CANCEL -> "Cancel"
                    Action.EDIT_LAYOUT ->
                        if (layout.preferences.rollForFirst)
                            "Confirm edit layout. Reset game progress and roll again on Start"
                        else "Confirm edit layout. Reset game progress"
                    Action.ROLL_DIE ->
                        layout.dieResult
                            ?.takeIf { it.sides == t.sides }
                            ?.value
                            ?.let {
                                "D${t.sides}, rolled $it. Tap to roll again"
                            } ?: "Roll D${t.sides}"
                    Action.ADD -> "Add a player"
                    Action.REMOVE ->
                        "Remove last player, " + layout.theme.label(game, game.players.last().id)
                    Action.DIVIDER -> "Divider"
                    Action.PRESET_UP -> "Next starting life for everyone"
                    Action.PRESET_DOWN -> "Previous starting life for everyone"
                    Action.ROTATE -> "Rotate 45 degrees"
                    Action.MORE ->
                        if (layout.atCommanderLimit(t)) "${p?.commanders?.size} commanders, maximum reached"
                        else "Add commander"
                    Action.LESS ->
                        if (p?.commanders?.size == 1) "Remove all commanders"
                        else "Remove commander"
                    Action.COMMANDERS ->
                        when {
                            t.caption.isNotEmpty() -> "${t.caption} commanders"
                            p?.commanders?.size == 1 -> "Remove all commanders"
                            p?.commanders?.isEmpty() == true -> "Enable commanders for everyone"
                            else -> "Commanders"
                        }
                    Action.CROWN ->
                        if (source != null) "Finish commander damage"
                        else "Commander ${t.caption}. Tap to deal damage. Hold for tax and details."
                    Action.DAMAGE_TOTAL -> {
                        val total = layout.damageDescription(t.commander, t.id)
                        if (source == null) "$total. Correct damage without changing life"
                        else total
                    }
                    Action.COUNTERS -> "Open counter picker"
                    Action.COUNTER_VALUE -> "${t.key}, $count. Adjust counter"
                    Action.COUNTER_PICK -> "${t.key}, $count. Add one"
                    Action.COUNTER_CUSTOM -> "Name a custom counter"
                    Action.COUNTER_CHAR -> requireNotNull(dial?.menu?.name).describe(t.key)
                    Action.COUNTER_SAVE ->
                        if (t.key.isBlank()) "Enter a counter name to save" else "Save ${t.key}"
                    Action.COUNTER_CANCEL -> "Cancel counter name"
                    Action.COUNTER_UP -> "$adjustment. Add one. Hold for ten."
                    Action.COUNTER_DOWN -> "$adjustment. Subtract one. Hold for ten."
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
        node.className =
            when {
                t.checked != null -> "android.widget.Switch"
                readOnly -> "android.widget.TextView"
                else -> "android.widget.Button"
            }
        t.checked?.let {
            node.isCheckable = true
            node.checked =
                if (it) AccessibilityNodeInfoCompat.CHECKED_STATE_TRUE
                else AccessibilityNodeInfoCompat.CHECKED_STATE_FALSE
        }
        node.isEnabled = motion.wheel.enabled(t.action) && (readOnly || layout.interactive(t))
        node.isSelected =
            t.action == motion.wheel.outer ||
                t == source ||
                (t.action == Action.PICK_THEME && t.key == layout.theme.id)
        node.isClickable = node.isEnabled && !readOnly
        if (node.isClickable) node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK)
        if (
            motion.roll != null ||
                t.action == Action.ROLL_DIE ||
                t.action == Action.COUNTER_SAVE ||
                (t.action == Action.HUB && dial?.menu?.editing == true)
        )
            node.liveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        if (layout.canHold(t)) {
            node.isLongClickable = node.isClickable
            if (node.isLongClickable) node.addAction(AccessibilityNodeInfoCompat.ACTION_LONG_CLICK)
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
        val layout = scene()
        val t = layout.virtualTarget(id) ?: return false
        if (
            action != AccessibilityNodeInfo.ACTION_CLICK &&
                action != AccessibilityNodeInfo.ACTION_LONG_CLICK
        )
            return false
        if (!layout.visible(t) || !motion.wheel.enabled(t.action) || !layout.interactive(t))
            return false
        if (action == AccessibilityNodeInfo.ACTION_LONG_CLICK && !layout.canHold(t)) return false
        activate(t, action == AccessibilityNodeInfo.ACTION_LONG_CLICK)
        sendEventForVirtualView(id, AccessibilityEvent.TYPE_VIEW_CLICKED)
        return true
    }
}
