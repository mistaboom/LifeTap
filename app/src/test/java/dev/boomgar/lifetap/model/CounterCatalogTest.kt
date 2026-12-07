package dev.boomgar.lifetap.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CounterCatalogTest {
    @Test
    fun pickerEntriesResolveToTheirOwnUniqueDefinitions() {
        val entries = CounterCatalog.builtIns
        assertEquals("Poison", entries.first().key)
        assertEquals(
            CounterSymbol.entries.filterNot { it == CounterSymbol.TEXT }.toSet(),
            entries.map { it.symbol }.toSet(),
        )
        assertEquals(entries.size, entries.distinctBy { it.key }.size)
        assertEquals(entries.size, entries.distinctBy { it.abbreviation }.size)
        for (entry in entries) {
            assertTrue(entry.key.isNotBlank() && entry.abbreviation.isNotBlank())
            assertEquals(entry, CounterCatalog.resolve(entry.key))
        }
    }

    @Test
    fun artworkAndTextBadgesUseTheSameCatalog() {
        assertEquals(CounterSymbol.POISON, CounterCatalog.resolve("Poison").symbol)
        assertEquals(CounterSymbol.ENERGY, CounterCatalog.resolve("Energy").symbol)
        assertEquals(CounterSymbol.RADIATION, CounterCatalog.resolve("Radiation").symbol)
        val experience = CounterCatalog.resolve("Experience")
        assertEquals(CounterSymbol.EXPERIENCE, experience.symbol)
        assertEquals("XP 12", experience.badge(12))
    }

    @Test
    fun customKeysStayDistinctAndKeepCompleteUnicodeCharacters() {
        assertEquals(CounterDefinition("poison", "po"), CounterCatalog.resolve("poison"))
        assertEquals("X 0", CounterCatalog.resolve("X").badge(0))
        assertEquals("A🌙 9", CounterCatalog.resolve("A🌙time").badge(9))
        assertEquals("🟢🌙", CounterCatalog.resolve("🟢🌙🌟").abbreviation)
    }
}
