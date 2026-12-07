package dev.boomgar.lifetap.model

/** The renderer supplies artwork for these symbols. Text counters use the abbreviation. */
enum class CounterSymbol {
    POISON,
    ENERGY,
    RADIATION,
    TEXT,
}

data class CounterDefinition(
    val key: String,
    val abbreviation: String,
    val symbol: CounterSymbol = CounterSymbol.TEXT,
) {
    fun badge(value: Int): String = "$abbreviation $value"
}

object CounterCatalog {
    // Keys are persisted in saved games. Keep this order for the picker.
    val builtIns =
        listOf(
            CounterDefinition("Poison", "Po", CounterSymbol.POISON),
            CounterDefinition("Energy", "En", CounterSymbol.ENERGY),
            CounterDefinition("Experience", "XP"),
            CounterDefinition("Radiation", "Ra", CounterSymbol.RADIATION),
            CounterDefinition("Tickets", "Ti"),
            CounterDefinition("Acorns", "Ac"),
            CounterDefinition("Speed", "Sp"),
            CounterDefinition("Ring", "Ri"),
            CounterDefinition("Storm", "St"),
        )
    private val byKey = builtIns.associateBy { it.key }

    fun resolve(key: String): CounterDefinition =
        byKey[key]
            ?: run {
                // Avoid splitting a surrogate pair when a custom label includes an emoji.
                val count = minOf(2, key.codePointCount(0, key.length))
                CounterDefinition(key, key.substring(0, key.offsetByCodePoints(0, count)))
            }
}
