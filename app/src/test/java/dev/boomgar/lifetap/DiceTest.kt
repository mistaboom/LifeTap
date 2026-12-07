package dev.boomgar.lifetap

import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class DiceTest {
    @Test
    fun allFacesAreReachableAndRollsStayInRange() {
        val random = Random(91)
        for (sides in Dice.sizes) {
            val values = List(2000) { Dice.roll(sides, random) }
            assertEquals((1..sides).toSet(), values.toSet())
        }
        assertThrows(IllegalArgumentException::class.java) { Dice.roll(0) }
    }

    @Test
    fun orientationMarksIncludeReversibleResultsAndSignedTotals() {
        for (text in listOf("6", "9", "16", "69", "99", "−6", "+9", "18")) assertTrue(
            text,
            needsOrientationMark(text),
        )
        for (text in listOf("0", "8", "11", "20", "100", "4", "37", "d6", "FIRST")) assertFalse(
            text,
            needsOrientationMark(text),
        )
    }
}
