package dev.boomgar.lifetap

internal data class TablePreferences(
    val rotateCommanderTotals: Boolean = true,
    val rollForFirst: Boolean = true,
)

sealed interface Panel {
    data class CommanderInfo(val id: Int, val commander: Int) : Panel

    data class Damage(val commander: Int, val target: Int, val correction: Boolean = false) : Panel
}
