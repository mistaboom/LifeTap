package dev.boomgar.lifetap

/** A seat-facing label draft. Opening a group never changes the text. */
internal data class CounterName(
    val text: String = "",
    private val group: String? = null,
    private val manualCase: Boolean? = null,
) {
    val key: String
        get() = text.trim()

    val inGroup: Boolean
        get() = group != null

    val uppercase: Boolean
        get() = manualCase ?: text.isEmpty()

    val choices: List<String>
        get() =
            if (group != null) group.map { it.toString() }
            else {
                val letters = if (uppercase) groups else groups.map { it.lowercase() }
                letters + listOf("123", "#?!", SPACE, DELETE, CASE)
            }

    fun select(choice: String): CounterName {
        if (choice !in choices) return this
        if (inGroup) return append(choice)
        return when (choice) {
            SPACE -> if (text.isBlank() || text.endsWith(' ')) this else append(" ")
            DELETE ->
                if (text.isEmpty()) this
                else copy(text = text.substring(0, text.offsetByCodePoints(text.length, -1)))
            CASE -> copy(manualCase = !uppercase)
            "123" -> copy(group = "1234567890")
            "#?!" -> copy(group = "#?!+-/.'_:&()")
            else -> copy(group = choice)
        }
    }

    private fun append(value: String) =
        copy(text = if (text.length < LIMIT) text + value else text, group = null)

    fun back(): CounterName? = if (inGroup) copy(group = null) else null

    companion object {
        const val LIMIT = 24
        const val SPACE = "Space"
        const val DELETE = "⌫"
        const val CASE = "Aa"
        private val groups = listOf("ABC", "DEF", "GHI", "JKL", "MNO", "PQR", "STU", "VWXYZ")
    }
}
