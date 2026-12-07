package dev.boomgar.lifetap

import dev.boomgar.lifetap.model.Game
import dev.boomgar.lifetap.model.Player

/** The gradient runs from light at the seat center to dark at its edges. */
data class Tint(val label: String, val light: Int, val dark: Int, val ink: Int)

private fun opaque(rgb: Int) = rgb or 0xff000000.toInt()

private fun seat(label: String, center: Int, edge: Int, ink: Int) =
    Tint(label, opaque(center), opaque(edge), opaque(ink))

private fun black(label: String, ink: Int) = seat(label, 0, 0, ink)

/** Stable IDs live in preferences. Seat slots stay in the game, independent of appearance. */
internal class TableTheme(
    val id: String,
    val name: String,
    val light: Boolean,
    base: Int,
    ring: Int,
    ink: Int,
    val palette: List<Tint>,
    divider: Int = base,
    val pill: Int = (base and 0xffffff) or 0x41000000,
    flagFill: Int = base,
) {
    init {
        require(palette.size == Game.MAX_PLAYERS)
    }

    val base = opaque(base)
    val ring = opaque(ring)
    val ink = opaque(ink)
    val divider = opaque(divider)
    val flagFill = opaque(flagFill)
    val confirmInk = opaque(if (light) 0x00653B else 0x72F4A5)
    val cancelInk = opaque(if (light) 0xB01734 else 0xFF888A)
    val resultFill = palette.first().ink

    private fun inkWithAlpha(alpha: Int) = (ink and 0xffffff) or (alpha shl 24)

    val menuOutline = inkWithAlpha(101)
    val dividerOutline = inkWithAlpha(85)
    val dividerSeparator = inkWithAlpha(64)
    val gripDots = inkWithAlpha(202)
    val winnerWash = inkWithAlpha(26)

    fun tint(player: Player) = palette[player.color.mod(palette.size)]

    fun label(game: Game, id: Int): String {
        val index = game.players.indexOfFirst { it.id == id }
        return tint(game.players[index]).label + " · " + (index + 1)
    }
}

/** Read each row in joining order. A two-seat table starts with the first pair. */
internal val tableThemes =
    listOf(
        TableTheme(
            "arcade",
            "Arcade",
            light = false,
            base = 0x101024,
            ring = 0x22213C,
            ink = 0xFFFAEF,
            palette =
                listOf(
                    seat("Cobalt", 0x2144B5, 0x101D61, 0xA5E3FF),
                    seat("Tangerine", 0xA53B05, 0x511603, 0xFFD373),
                    seat("Lime", 0x366505, 0x142F08, 0xC3FF53),
                    seat("Fuchsia", 0x951459, 0x490636, 0xFFA4E2),
                    seat("Cyan", 0x006568, 0x003236, 0x52FFF0),
                    seat("Lavender", 0x6028A1, 0x300956, 0xE3BBFF),
                ),
        ),
        TableTheme(
            "blackout",
            "Blackout",
            light = false,
            base = 0,
            ring = 0x101013,
            ink = 0xFFFFFF,
            palette =
                listOf(
                    black("Ice", 0x64E9FF),
                    black("Amber", 0xFFCA46),
                    black("Mint", 0x6BFF8A),
                    black("Pink", 0xFF81CB),
                    black("Lilac", 0xBDABFF),
                    black("Flame", 0xFF7560),
                ),
            divider = 0x66666C,
            pill = opaque(0x101013),
            flagFill = 0x18181C,
        ),
        TableTheme(
            "sorbet",
            "Sorbet",
            light = true,
            base = 0xFFF9F5,
            ring = 0xF4E6E8,
            ink = 0x321E39,
            palette =
                listOf(
                    seat("Apricot", 0xFFCB91, 0xFFA379, 0x632200),
                    seat("Periwinkle", 0xCFCEFF, 0xABA9FA, 0x291966),
                    seat("Pistachio", 0xD7F7A3, 0xA5DD82, 0x16461F),
                    seat("Berry", 0xFFBCD7, 0xF68AB4, 0x6A0936),
                    seat("Sky", 0xAAEFF9, 0x78CBEF, 0x004059),
                    seat("Lemon", 0xFFF49B, 0xF8D957, 0x503D00),
                ),
        ),
        TableTheme(
            "tide",
            "Tide",
            light = false,
            base = 0x051722,
            ring = 0x102C3B,
            ink = 0xE7FCFF,
            palette =
                listOf(
                    seat("Surf", 0x026054, 0x002C34, 0x70FFE3),
                    seat("Indigo", 0x303E86, 0x0E1943, 0xBCBFFF),
                    seat("Sand", 0x68552B, 0x382C1E, 0xFFE09B),
                    seat("Glacier", 0x00517F, 0x002744, 0x7BDBFF),
                    seat("Anemone", 0x723251, 0x391C3D, 0xFFA7CD),
                    seat("Kelp", 0x385435, 0x132F23, 0xB5F599),
                ),
        ),
        TableTheme(
            "ember",
            "Ember",
            light = false,
            base = 0x1B100E,
            ring = 0x352421,
            ink = 0xFFF0D2,
            palette =
                listOf(
                    seat("Scarlet", 0x8E161E, 0x3B080F, 0xFFADA0),
                    seat("Honey", 0x744400, 0x392006, 0xFFD24D),
                    seat("Sage", 0x44542D, 0x242C15, 0xC4DF90),
                    seat("Mulberry", 0x642549, 0x321322, 0xF5ABD7),
                    seat("Copper", 0x853408, 0x461808, 0xFFB166),
                    seat("Slate", 0x364B5B, 0x1B212A, 0xACDAE4),
                ),
        ),
        TableTheme(
            "paper",
            "Paper",
            light = true,
            base = 0xFFFCED,
            ring = 0xEFE9D7,
            ink = 0x28251F,
            palette =
                listOf(
                    seat("Ink", 0xF7F5E9, 0xDEE6E6, 0x113E68),
                    seat("Vermilion", 0xFFF4DF, 0xF7DBCA, 0xA62D17),
                    seat("Pine", 0xF3F6DE, 0xD7E8CE, 0x135637),
                    seat("Plum", 0xFBF0EE, 0xE7DBEB, 0x63266E),
                    seat("Ochre", 0xFFF7D8, 0xF5E3AF, 0x774900),
                    seat("Teal", 0xEDF7ED, 0xCFE6E1, 0x00545D),
                ),
            divider = 0x928D83,
            pill = 0x70FFFFFF,
        ),
    )
