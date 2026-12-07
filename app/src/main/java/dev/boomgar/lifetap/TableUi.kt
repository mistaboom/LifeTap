package dev.boomgar.lifetap

sealed interface Panel {
    data class CommanderInfo(val id: Int, val commander: Int) : Panel

    data class Damage(val commander: Int, val target: Int, val correction: Boolean = false) : Panel
}
