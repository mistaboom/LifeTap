package dev.boomgar.lifetap

import androidx.core.graphics.toColorInt
import dev.boomgar.lifetap.model.*

data class Tint(val label: String, val light: Int, val dark: Int, val ink: Int)

private fun tint(label: String, a: String, b: String, c: String) =
    Tint(label, ("#" + a).toColorInt(), ("#" + b).toColorInt(), ("#" + c).toColorInt())

val palette =
    listOf(
        tint("Jade", "11665E", "093333", "A1F8DA"),
        tint("Coral", "984336", "492128", "FFC5A5"),
        tint("Violet", "634A90", "2C244D", "E1CAFF"),
        tint("Blue", "235D90", "122E50", "ACDFFF"),
        tint("Gold", "815D1B", "3F3018", "FFE294"),
        tint("Rose", "8C395E", "462036", "FFBFD9"),
    )
val Player.tint
    get() = palette[color.mod(palette.size)]

fun Game.label(id: Int): String {
    val index = players.indexOfFirst { it.id == id }
    return players[index].tint.label + " · " + (index + 1)
}

sealed interface Panel {
    data object Menu : Panel

    data object Rematch : Panel

    data object Help : Panel

    data class Seat(val id: Int) : Panel

    data class Remove(val index: Int) : Panel

    data object Disable : Panel

    data class Commanders(val id: Int) : Panel

    data class CommanderInfo(val id: Int, val commander: Int) : Panel

    data class Damage(val commander: Int, val target: Int, val correction: Boolean = false) : Panel

    data class Counters(val id: Int) : Panel

    data class Count(val id: Int, val key: String) : Panel

    data class Custom(val id: Int) : Panel
}
