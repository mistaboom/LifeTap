package dev.boomgar.lifetap

import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.geometry.direction
import dev.boomgar.lifetap.model.CounterCatalog
import dev.boomgar.lifetap.model.Player
import kotlin.math.min

/** A null key selects a symbol. An existing key edits that counter in place. */
internal data class CounterMenu(
    val id: Int,
    val key: String? = null,
    val name: CounterName? = null,
) {
    fun selects(t: Target) =
        t.id == id &&
            if (key == null) t.action == Action.COUNTERS
            else t.action == Action.COUNTER_VALUE && t.key == key
}

internal val counterActions =
    setOf(
        Action.COUNTER_PICK,
        Action.COUNTER_CUSTOM,
        Action.COUNTER_CHAR,
        Action.COUNTER_SAVE,
        Action.COUNTER_CANCEL,
        Action.COUNTER_UP,
        Action.COUNTER_DOWN,
    )

/** One seat-oriented ring shared by the symbol picker, name entry and quantity controls. */
internal class CounterDial(
    val menu: CounterMenu,
    val player: Player,
    val center: Pt,
    val radius: Float,
) {
    val angle = player.rotation.toFloat()
    val inner =
        radius *
            if (menu.key == null) TableMetrics.pickerCenterFraction
            else TableMetrics.adjustmentCenterFraction
    val value = player.counters[menu.key] ?: 0
    private val ring = (inner + radius) / 2f

    private fun button(action: Action, local: Pt, size: Float, key: String = "") =
        Target(action, center + local.rotate(angle), size, player.id, angle = angle, key = key)

    val wedges: List<Target> = run {
        val items =
            when {
                menu.key != null ->
                    listOf(Action.COUNTER_UP to menu.key, Action.COUNTER_DOWN to menu.key)
                menu.name != null -> menu.name.choices.map { Action.COUNTER_CHAR to it }
                else ->
                    CounterCatalog.builtIns.map { Action.COUNTER_PICK to it.key } +
                        (Action.COUNTER_CUSTOM to "")
            }
        val size =
            min((radius - inner) / 2f, ring * kotlin.math.sin(Math.PI / items.size).toFloat())
        items.mapIndexed { i, (action, key) ->
            button(action, direction(-90f + i * 360f / items.size) * ring, size, key)
        }
    }
    val middle =
        if (menu.name == null) {
            listOf(button(Action.HUB, Pt(0f, 0f), inner))
        } else {
            listOf(
                button(Action.COUNTER_CANCEL, Pt(-inner * .39f, inner * .33f), inner * .32f),
                button(
                    Action.COUNTER_SAVE,
                    Pt(inner * .39f, inner * .33f),
                    inner * .32f,
                    menu.name.key,
                ),
            )
        }

    fun hit(point: Pt): Target {
        val distance = (point - center).length()
        if (distance > radius) return Target(Action.BACKGROUND, point, 0f)
        if (distance > inner) return wedges.minBy { (point - it.at).length() }
        if (menu.name == null) return middle.single()
        return middle.firstOrNull { it.contains(point) } ?: Target(Action.BACKGROUND, point, 0f)
    }
}
