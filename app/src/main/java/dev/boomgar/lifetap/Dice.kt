package dev.boomgar.lifetap

import kotlin.random.Random

internal data class DieResult(val sides: Int, val value: Int)

/** Ordinary rolls are independent. Repeating a result is valid, including on the same die. */
internal object Dice {
    val sizes = listOf(2, 4, 6, 8, 10, 12, 20, 100)

    fun roll(sides: Int, random: Random = Random.Default): Int {
        require(sides in sizes)
        return random.nextInt(1, sides + 1)
    }
}
