package dev.boomgar.lifetap

import org.junit.Assert.*
import org.junit.Test

class CounterNameTest {
    private fun CounterName.type(vararg choices: String) = choices.fold(this, CounterName::select)

    @Test
    fun eachCharacterReturnsToGroupsAndOnlyTheFirstDefaultsToUppercase() {
        val name = CounterName().type("STU", "S", "pqr", "p", "abc", "a", "pqr", "r", "jkl", "k")
        assertEquals("Spark", name.key)
        assertFalse(name.inGroup)
        val suffix = name.type("Space", "Aa", "GHI", "I", "123", "2", "#?!", "+")
        assertEquals("Spark I2+", suffix.key)
        assertEquals("Spark I2", suffix.select("⌫").key)
        assertEquals("Spark", name.select("Space").key)
    }

    @Test
    fun eachRingFitsAndAllLettersAndDigitsAreReachable() {
        for (name in listOf(CounterName(), CounterName().select("Aa"))) {
            val rings = name.choices.map(name::select).filter { it.inGroup }
            for (ring in rings + name) {
                assertTrue(ring.choices.size in 1..13)
                assertEquals(ring.choices, ring.choices.distinct())
            }
            val symbols = rings.flatMap { it.choices }.joinToString("")
            assertTrue(
                symbols.contains(
                    if (name.uppercase) "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
                    else "abcdefghijklmnopqrstuvwxyz"
                )
            )
            assertTrue(('0'..'9').all { it in symbols })
        }
    }

    @Test
    fun backClosesOneLevelAndStaleChoicesDoNothing() {
        val draft = CounterName().type("ABC", "A")
        val letters = draft.select("def")
        assertEquals(listOf("d", "e", "f"), letters.choices)
        assertEquals(letters, letters.select("123"))
        assertEquals(draft, letters.back())
        assertNull(draft.back())
        assertEquals("", CounterName().type("Space", "⌫").text)
    }

    @Test
    fun limitStillAllowsCorrectionAndDeleteKeepsUnicodeIntact() {
        val full = CounterName("x".repeat(CounterName.LIMIT))
        assertEquals(full, full.type("abc", "a"))
        assertEquals(full, full.select("Space"))
        assertEquals(full.text.dropLast(1) + "a", full.type("⌫", "abc", "a").text)
        assertEquals("A", CounterName("A🌙").select("⌫").text)
    }
}
