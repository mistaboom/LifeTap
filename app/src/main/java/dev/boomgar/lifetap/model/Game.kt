package dev.boomgar.lifetap.model

import kotlin.random.Random
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Damage is keyed by recipient ID. Seat order, color and rotation can all change. */
@Serializable
data class Commander(
    val id: Int,
    val casts: Int = 0,
    val damage: Map<Int, Int> = emptyMap(),
) {
    val tax: Int
        get() = (casts * 2L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
}

@Serializable
data class Player(
    val id: Int,
    val color: Int,
    val life: Int,
    val rotation: Int = 0,
    val commanders: List<Commander> = emptyList(),
    val counters: Map<String, Int> = emptyMap(),
    val pinned: String? = null,
    val rotationFixed: Boolean = false,
) {
    /** An explicit choice survives a seat change even when it equals the old default. */
    fun withRotation(degrees: Int) = copy(rotation = degrees.mod(360), rotationFixed = true)

    val visibleCounter: String?
        get() = pinned?.takeIf { it in counters } ?: counters.keys.firstOrNull()
}

@Serializable
data class Game(
    val players: List<Player>,
    /** Empty means the dividers adapt to the measured screen. A drag stores explicit angles. */
    val angles: List<Float>,
    val playing: Boolean = false,
    val startingLife: Int = 40,
    private val nextId: Int =
        players.maxOf { p ->
            maxOf(p.id, p.commanders.maxOfOrNull { it.id } ?: 0)
        } + 1,
    val openingRoll: Map<Int, Int> = emptyMap(),
    /** Identifies a fresh roll even when two games happen to draw identical values. */
    val openingRollNumber: Long = 0,
    /** Older games already finished their opening animation before this flag existed. */
    val showOpeningRoll: Boolean = false,
) {
    val openingWinnerId: Int?
        get() = openingRoll.maxByOrNull { it.value }?.key

    fun start(random: Random = Random.Default): Game {
        if (openingRoll.isNotEmpty()) return copy(playing = true)
        return copy(
            playing = true,
            openingRoll = rollDistinct(players.map { it.id }, random),
            openingRollNumber = openingRollNumber + 1,
            showOpeningRoll = true,
        )
    }

    fun dismissOpeningRoll() = if (showOpeningRoll) copy(showOpeningRoll = false) else this

    fun edit() = copy(playing = false, showOpeningRoll = false)

    /** Preserve the layout, including which counters each seat has chosen to show. */
    fun newGame() =
        copy(
            openingRoll = emptyMap(),
            showOpeningRoll = false,
            players =
                players.map { p ->
                    p.copy(
                        life = startingLife,
                        commanders = p.commanders.map { Commander(it.id) },
                        counters = p.counters.mapValues { 0 },
                    )
                },
        )

    fun setStartingLife(value: Int) =
        if (value == startingLife) this
        else
            copy(
                startingLife = value,
                players = players.map { it.copy(life = value) },
            )

    /** Walk in the requested direction even when an older save has a custom total. */
    fun stepStartingLife(up: Boolean): Game {
        if (playing) return this
        val next =
            if (up) {
                startingLifePresets.firstOrNull { it > startingLife } ?: startingLifePresets.last()
            } else {
                startingLifePresets.lastOrNull { it < startingLife } ?: startingLifePresets.first()
            }
        return setStartingLife(next)
    }

    fun update(id: Int, change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    fun adjustLife(id: Int, delta: Int) = update(id) { it.copy(life = it.life.plusBounded(delta)) }

    fun setCounter(id: Int, key: String, value: Int?) =
        update(id) {
            it.copy(
                counters = if (value == null) it.counters - key else it.counters + (key to value),
                pinned = it.pinned.takeUnless { pin -> pin == key && value == null },
            )
        }

    /** Insert before [index], or append when index equals the player count. */
    fun addPlayer(index: Int, angles: List<Float> = emptyList()): Game {
        if (players.size >= MAX_PLAYERS || index !in 0..players.size) return this
        val color = (0 until MAX_PLAYERS).first { c -> players.none { it.color == c } }
        val commanders =
            if (players.any { it.commanders.isNotEmpty() }) {
                listOf(Commander(nextId + 1))
            } else emptyList()
        val added = Player(nextId, color, startingLife, commanders = commanders)
        val seats = players.toMutableList().apply { add(index, added) }
        return copy(nextId = nextId + 1 + commanders.size).arrange(seats, angles)
    }

    fun removePlayer(id: Int, angles: List<Float> = emptyList()): Game {
        if (players.size <= MIN_PLAYERS || players.none { it.id == id }) return this
        val seats =
            players
                .filterNot { it.id == id }
                .map { p ->
                    p.copy(commanders = p.commanders.map { it.copy(damage = it.damage - id) })
                }
        return arrange(seats, angles)
    }

    private fun arrange(seats: List<Player>, rays: List<Float>): Game {
        require(rays.isEmpty() || rays.size == seats.size)
        val oldFacing = defaultRotations(players.size)
        val newFacing = defaultRotations(seats.size)
        return copy(
            angles = rays,
            openingRoll = emptyMap(),
            showOpeningRoll = false,
            players =
                seats.mapIndexed { i, p ->
                    // Older saves lack rotationFixed. A nondefault angle was a manual edit.
                    val oldIndex = players.indexOfFirst { it.id == p.id }
                    val manual =
                        p.rotationFixed || (oldIndex >= 0 && p.rotation != oldFacing[oldIndex])
                    if (manual) p.copy(rotationFixed = true) else p.copy(rotation = newFacing[i])
                },
        )
    }

    fun addCommander(id: Int): Game {
        val player = players.find { it.id == id } ?: return this
        if (player.commanders.isEmpty()) {
            return copy(
                players =
                    players.mapIndexed { i, p ->
                        p.copy(commanders = listOf(Commander(nextId + i)))
                    },
                nextId = nextId + players.size,
            )
        }
        return update(id) { it.copy(commanders = it.commanders + Commander(nextId)) }
            .copy(nextId = nextId + 1)
    }

    fun removeCommander(id: Int, index: Int): Game {
        val player = players.find { it.id == id } ?: return this
        if (index !in player.commanders.indices) return this
        if (player.commanders.size == 1) return disableCommanders()
        return update(id) {
            it.copy(commanders = it.commanders.filterIndexed { i, _ -> i != index })
        }
    }

    fun disableCommanders() = copy(players = players.map { it.copy(commanders = emptyList()) })

    private fun updateCommander(id: Int, change: (Commander) -> Commander) =
        copy(
            players =
                players.map { p ->
                    if (p.commanders.none { it.id == id }) p
                    else
                        p.copy(
                            commanders = p.commanders.map { if (it.id == id) change(it) else it }
                        )
                }
        )

    fun setCasts(commanderId: Int, value: Int) =
        updateCommander(commanderId) { it.copy(casts = value.coerceAtLeast(0)) }

    /** Correct a running total independently of life. */
    fun setDamage(commanderId: Int, targetId: Int, value: Int): Game {
        if (players.none { it.id == targetId }) return this
        return updateCommander(commanderId) {
            val damage = if (value <= 0) it.damage - targetId else it.damage + (targetId to value)
            it.copy(damage = damage)
        }
    }

    fun dealDamage(
        commanderId: Int,
        targetId: Int,
        amount: Int,
        subtractLife: Boolean = true,
    ): Game {
        if (amount <= 0) return this
        val commander =
            players.firstNotNullOfOrNull { p ->
                p.commanders.find { it.id == commanderId }
            } ?: return this
        val total = (commander.damage[targetId] ?: 0).plusBounded(amount)
        val result = setDamage(commanderId, targetId, total)
        return if (subtractLife) result.adjustLife(targetId, -amount) else result
    }

    fun encode(): String = json.encodeToString(this)

    companion object {
        const val MIN_PLAYERS = 2
        const val MAX_PLAYERS = 6
        val startingLifePresets = listOf(20, 25, 30, 40, 60)
        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        fun create(
            count: Int = 4,
            angles: List<Float> = emptyList(),
            startingLife: Int = 40,
            commanders: Boolean = true,
        ): Game {
            require(count in MIN_PLAYERS..MAX_PLAYERS)
            require(angles.isEmpty() || angles.size == count)
            val facing = defaultRotations(count)
            val seats =
                List(count) { i ->
                    Player(
                        id = i + 1,
                        color = i,
                        life = startingLife,
                        rotation = facing[i],
                        commanders =
                            if (commanders) listOf(Commander(count + i + 1)) else emptyList(),
                    )
                }
            return Game(seats, angles, startingLife = startingLife)
        }

        fun decode(text: String): Game =
            json.decodeFromString<Game>(text).also { game ->
                val seats = game.players
                require(seats.size in MIN_PLAYERS..MAX_PLAYERS)
                require(game.angles.isEmpty() || game.angles.size == seats.size)
                require(game.angles.all { it.isFinite() })
                val ids = seats.map { it.id } + seats.flatMap { p -> p.commanders.map { it.id } }
                require(ids.distinct().size == ids.size && ids.all { it < game.nextId })
                require(seats.all { it.commanders.isEmpty() == seats.first().commanders.isEmpty() })
                if (game.openingRoll.isNotEmpty()) {
                    require(game.openingRoll.keys == seats.map { it.id }.toSet())
                    val rolls = game.openingRoll.values
                    require(rolls.all { it in 1..20 } && rolls.distinct().size == seats.size)
                }
            }
    }
}

/** Clockwise seat order, with the numbers facing the nearest table edge by default. */
private fun defaultRotations(count: Int): List<Int> =
    when (count) {
        2 -> listOf(180, 0)
        3 -> listOf(180, 270, 90)
        4 -> listOf(90, 270, 270, 90)
        5 -> listOf(180, 270, 270, 90, 90)
        6 -> listOf(180, 270, 270, 0, 90, 90)
        else -> error("Supported table sizes are 2 through 6")
    }

private fun Int.plusBounded(delta: Int): Int =
    (toLong() + delta).coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
