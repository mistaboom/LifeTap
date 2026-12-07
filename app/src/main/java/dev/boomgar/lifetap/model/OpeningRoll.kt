package dev.boomgar.lifetap.model

import kotlin.random.Random

/**
 * Deal a shuffled set of d20 faces without replacement. Every seat has the same chance of receiving
 * the highest face, and even a full table has a single winner.
 */
fun rollDistinct(ids: List<Int>, random: Random = Random.Default): Map<Int, Int> {
    require(ids.size <= 20 && ids.distinct().size == ids.size)
    return ids.zip((1..20).shuffled(random)).toMap()
}
