package dev.boomgar.lifetap

import dev.boomgar.lifetap.model.*

val Player.tint
    get() = LifeTapTheme.palette.let { it[color.mod(it.size)] }

fun Game.label(id: Int): String {
    val index = players.indexOfFirst { it.id == id }
    return players[index].tint.label + " · " + (index + 1)
}

sealed interface Panel {
    data object Menu : Panel

    data object Rematch : Panel

    data object Help : Panel

    data object Disable : Panel

    data class Commanders(val id: Int) : Panel

    data class CommanderInfo(val id: Int, val commander: Int) : Panel

    data class Damage(val commander: Int, val target: Int, val correction: Boolean = false) : Panel

    data class Counters(val id: Int) : Panel

    data class Count(val id: Int, val key: String) : Panel

    data class Custom(val id: Int) : Panel
}
