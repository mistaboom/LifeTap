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
    // Retained for round-tripping older saves. All counters now have their own flags.
    val pinned: String? = null,
    val rotationFixed: Boolean = false,
) {
    /** An explicit choice survives a seat change even when it equals the old default. */
    fun withRotation(degrees: Int) = copy(rotation = degrees.mod(360), rotationFixed = true)
}

/** Counter choices can change during play, including removal of a configured counter. */
@Serializable data class CounterSetup(val values: Map<String, Int>, val pinned: String?)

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
    /** Null in setup and in older saves that predate recording the starting counters. */
    private val setupCounters: Map<Int, CounterSetup>? = null,
) {
    val openingWinnerId: Int?
        get() = openingRoll.maxByOrNull { it.value }?.key

    fun start(random: Random = Random.Default, rollForFirst: Boolean = true): Game {
        if (playing && openingRoll.isNotEmpty()) return this
        return copy(
            playing = true,
            setupCounters =
                setupCounters
                    ?: players.associate { it.id to CounterSetup(it.counters, it.pinned) },
            openingRoll = if (rollForFirst) rollDistinct(players.map { it.id }, random) else emptyMap(),
            openingRollNumber = if (rollForFirst) openingRollNumber + 1 else openingRollNumber,
            showOpeningRoll = rollForFirst,
        )
    }

    fun dismissOpeningRoll() = if (showOpeningRoll) copy(showOpeningRoll = false) else this

    /** Return to the configured table and discard everything recorded during play. */
    fun edit(): Game {
        val layout = if (playing || openingRoll.isNotEmpty()) reset(editing = true) else this
        return layout.withOrderedPalette()
    }

    /** Only the palette slot belongs here. The theme owns its color. */
    private fun withOrderedPalette(): Game =
        if (players.indices.all { players[it].color == it }) this
        else copy(players = players.mapIndexed { index, player -> player.copy(color = index) })

    /** Preserve the layout, including which counters each seat has chosen to show. */
    fun newGame() = reset(editing = false)

    private fun reset(editing: Boolean) =
        copy(
            playing = playing && !editing,
            setupCounters = if (editing) null else setupCounters,
            openingRoll = emptyMap(),
            showOpeningRoll = false,
            players =
                players.map { p ->
                    // Older saves lack a baseline. Keep their counter types at zero.
                    val configured = if (editing) setupCounters?.get(p.id) else null
                    p.copy(
                        life = startingLife,
                        commanders = p.commanders.map { Commander(it.id) },
                        counters = configured?.values ?: p.counters.mapValues { 0 },
                        pinned = if (configured == null) p.pinned else configured.pinned,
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

    /** A new counter joins the end of the row. Changing its value keeps its place. */
    fun adjustCounter(id: Int, key: String, delta: Int): Game {
        if (delta == 0 || key.isBlank()) return this
        val player = players.firstOrNull { it.id == id } ?: return this
        val current = player.counters[key]
        val next = (current ?: 0).coerceAtLeast(0).plusBounded(delta).takeIf { it > 0 }
        return if (next == current) this else setCounter(id, key, next)
    }

    fun setCounter(id: Int, key: String, value: Int?) =
        update(id) {
            it.copy(
                counters = if (value == null) it.counters - key else it.counters + (key to value),
                pinned = it.pinned.takeUnless { pin -> pin == key && value == null },
            )
        }

    /** Every divider changes the same roster, always at its end. */
    fun addPlayer(): Game {
        if (players.size >= MAX_PLAYERS) return this
        val commanders =
            if (players.any { it.commanders.isNotEmpty() }) {
                listOf(Commander(nextId + 1))
            } else emptyList()
        val added = Player(nextId, players.size, startingLife, commanders = commanders)
        return copy(nextId = nextId + 1 + commanders.size).arrange(players + added)
    }

    fun removePlayer(): Game {
        if (players.size <= MIN_PLAYERS) return this
        val id = players.last().id
        val seats =
            players.dropLast(1).map { p ->
                p.copy(commanders = p.commanders.map { it.copy(damage = it.damage - id) })
            }
        return arrange(seats)
    }

    private fun arrange(seats: List<Player>): Game {
        val oldFacing = defaultRotations(players.size)
        val newFacing = defaultRotations(seats.size)
        return copy(
                angles = emptyList(),
                openingRoll = emptyMap(),
                showOpeningRoll = false,
                players =
                    seats.mapIndexed { i, p ->
                        // Older saves lack rotationFixed. A nondefault angle was a manual edit.
                        val manual =
                            p.rotationFixed || (i < oldFacing.size && p.rotation != oldFacing[i])
                        p.copy(
                            rotation = if (manual) p.rotation else newFacing[i],
                            rotationFixed = manual,
                        )
                    },
            )
            .withOrderedPalette()
    }

    fun addCommander(id: Int): Game {
        val player = players.find { it.id == id } ?: return this
        if (player.commanders.size >= MAX_COMMANDERS) return this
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

    private fun changeDamage(commanderId: Int, targetId: Int, update: (Int) -> Int): Game {
        if (players.none { it.id == targetId }) return this
        return updateCommander(commanderId) {
            val value = update(it.damage[targetId] ?: 0)
            val damage = if (value <= 0) it.damage - targetId else it.damage + (targetId to value)
            it.copy(damage = damage)
        }
    }

    /** Correct a running total independently of life. */
    fun setDamage(commanderId: Int, targetId: Int, value: Int) =
        changeDamage(commanderId, targetId) { value }

    /** Direct flag edits correct the recorded total without changing the recipient's life. */
    fun adjustDamage(commanderId: Int, targetId: Int, delta: Int) =
        changeDamage(commanderId, targetId) { it.plusBounded(delta) }

    fun dealDamage(
        commanderId: Int,
        targetId: Int,
        amount: Int,
        subtractLife: Boolean = true,
    ): Game {
        if (amount <= 0) return this
        if (players.none { p -> p.commanders.any { it.id == commanderId } }) return this
        val result = adjustDamage(commanderId, targetId, amount)
        return if (subtractLife) result.adjustLife(targetId, -amount) else result
    }

    /** Apply the same amount to life and commander damage with opposite signs, even at limits. */
    fun adjustCommanderLife(commanderId: Int, targetId: Int, delta: Int): Game {
        val recipient = players.find { it.id == targetId } ?: return this
        val commander =
            players.firstNotNullOfOrNull { owner ->
                if (owner.id == targetId) null else owner.commanders.find { it.id == commanderId }
            } ?: return this
        val damage = commander.damage[targetId] ?: 0
        val life = recipient.life.toLong()
        val minimum = maxOf(Int.MIN_VALUE - life, damage.toLong() - Int.MAX_VALUE)
        val maximum = minOf(Int.MAX_VALUE - life, damage.toLong())
        val applied = delta.toLong().coerceIn(minimum, maximum).toInt()
        if (applied == 0) return this
        return setDamage(commanderId, targetId, damage - applied).adjustLife(targetId, applied)
    }

    fun encode(): String = json.encodeToString(this)

    companion object {
        const val MIN_PLAYERS = 2
        const val MAX_PLAYERS = 6
        // A shared Two-Headed Giant seat can represent two players with two commanders each.
        const val MAX_COMMANDERS = 4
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

        fun decode(text: String): Game = decode(text) {}

        internal fun decode(text: String, onCommanderMigration: (Game) -> Unit): Game {
            val game = json.decodeFromString<Game>(text)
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
            // Normalize older layouts only in setup. Never change seat colors mid-match.
            val restored = if (game.playing) game else game.edit()
            if (seats.none { it.commanders.size > MAX_COMMANDERS }) return restored

            // Keep the supported commanders, their history and the original ID sequence. Preserve life
            // exactly because past damage may have been recorded independently of life.
            return restored
                .copy(
                    players =
                        restored.players.map {
                            it.copy(commanders = it.commanders.take(MAX_COMMANDERS))
                        }
                )
                .also(onCommanderMigration)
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
