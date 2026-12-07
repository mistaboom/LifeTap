package dev.boomgar.lifetap

import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.model.CounterCatalog
import dev.boomgar.lifetap.model.Player

/** The recipient owns the editor. A damage flag also identifies the exact source crown. */
internal data class CounterMenu(
    val id: Int,
    val key: String? = null,
    val name: CounterName? = null,
    val commander: Int = -1,
) {
    val editing
        get() = key != null || commander >= 0

    fun selects(t: Target) =
        t.id == id &&
            when {
                commander >= 0 -> t.action == Action.DAMAGE_TOTAL && t.commander == commander
                key != null -> t.action == Action.COUNTER_VALUE && t.key == key
                else -> t.action == Action.COUNTERS
            }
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

/** A single ring adjusts a flag. The symbol and character pickers use two equal bands. */
internal class CounterDial(
    val menu: CounterMenu,
    val player: Player,
    val center: Pt,
    val inner: Float,
    val radius: Float,
    val source: CommanderDisplay?,
) {
    val angle = player.rotation.toFloat()
    val value =
        if (source != null) source.commander.damage[player.id] ?: 0
        else player.counters[menu.key] ?: 0
    private val split = (inner + radius) / 2f

    private fun ring(
        from: Float,
        to: Float,
        items: List<Pair<Action, String>>,
        start: Float = -90f,
    ) =
        DialRing(from, to, center, items.size, angle + start) { i, at, size ->
            val (action, key) = items[i]
            Target(
                action,
                at,
                size,
                player.id,
                commander = menu.commander,
                angle = angle,
                key = key,
            )
        }

    val rings =
        when {
            menu.editing ->
                listOf(
                    ring(
                        inner,
                        radius,
                        listOf(
                            Action.COUNTER_UP to menu.key.orEmpty(),
                            Action.COUNTER_DOWN to menu.key.orEmpty(),
                        ),
                    )
                )
            menu.name != null ->
                listOf(
                    ring(
                        inner,
                        split,
                        listOf(Action.COUNTER_SAVE to menu.name.key, Action.COUNTER_CANCEL to ""),
                        0f,
                    ),
                    ring(split, radius, menu.name.choices.map { Action.COUNTER_CHAR to it }),
                )
            else -> {
                val symbols = CounterCatalog.builtIns.map { Action.COUNTER_PICK to it.key }
                listOf(
                    ring(inner, split, symbols.take(TableMetrics.primarySymbols)),
                    ring(
                        split,
                        radius,
                        symbols.drop(TableMetrics.primarySymbols) + (Action.COUNTER_CUSTOM to ""),
                    ),
                )
            }
        }

    val middle =
        if (menu.name == null) listOf(Target(Action.HUB, center, inner, player.id, angle = angle))
        else emptyList()
    val wedges = rings.flatMap { it.buttons }

    fun hit(point: Pt): Target {
        val distance = (point - center).length()
        if (distance <= inner) return middle.firstOrNull() ?: Target(Action.BACKGROUND, point, 0f)
        return rings.firstOrNull { distance <= it.outer }?.nearest(point)
            ?: Target(Action.BACKGROUND, point, 0f)
    }
}
