package dev.boomgar.lifetap

import dev.boomgar.lifetap.model.Game
import dev.boomgar.lifetap.model.Player
import kotlin.math.roundToInt

/** The gradient runs from light at the seat center to dark at its edges. */
data class Tint(val label: String, val light: Int, val dark: Int, val ink: Int)

private fun opaque(rgb: Int) = rgb or 0xff000000.toInt()

private fun seat(label: String, center: Int, edge: Int, ink: Int) =
    Tint(label, opaque(center), opaque(edge), opaque(ink))

/** Stable IDs live in preferences. Seat slots stay in the game, independent of appearance. */
internal class TableTheme(
    val id: String,
    val name: String,
    val light: Boolean,
    base: Int,
    ring: Int,
    ink: Int,
    val palette: List<Tint>,
    divider: Int = ink,
    val pill: Int = (base and 0xffffff) or 0x41000000,
    flagFill: Int = base,
    val monochrome: Boolean = false,
    val glow: LifeTapTheme.Glow? = null,
) {
    init {
        require(palette.size == Game.MAX_PLAYERS)
    }

    val base = opaque(base)
    val ring = opaque(ring)
    val ink = opaque(ink)
    val divider = opaque(divider)
    val flagFill = opaque(flagFill)
    val confirmInk =
        when {
            monochrome -> this.ink
            light -> opaque(0x00653B)
            else -> opaque(0x72F4A5)
        }
    val cancelInk =
        when {
            monochrome -> opaque(0xCCCCCC)
            light -> opaque(0xB01734)
            else -> opaque(0xFF888A)
        }
    val accent = palette.first().ink

    // Stable action colors even when seats leave or the menu order changes.
    fun actionInk(action: Action): Int =
        when (action) {
            Action.DICE,
            Action.TOGGLE_FIRST_ROLL,
            Action.ROLL_DIE -> accent
            Action.RESTART -> palette[1].ink
            Action.PENCIL -> palette[2].ink
            Action.PREFERENCES,
            Action.TOGGLE_ROTATION -> palette[3].ink
            Action.THEMES -> palette[4].ink
            else -> ink
        }

    fun separator(opacity: Float = 1f): Int {
        val alpha = (LifeTapTheme.Board.separatorOpacity * opacity).roundToInt()
        return (divider and 0xffffff) or (alpha shl 24)
    }

    val winnerWash = (ink and 0xffffff) or 0x1A000000

    fun tint(player: Player) = palette[player.color.mod(palette.size)]

    fun label(game: Game, id: Int): String {
        val index = game.players.indexOfFirst { it.id == id }
        val label = tint(game.players[index]).label
        return if (monochrome) "Seat $label" else label + " · " + (index + 1)
    }
}

/** Read each row in joining order. A two-seat table starts with the first pair. */
internal val tableThemes =
    listOf(
        // Glacial cyan through blue to periwinkle, returning through lighter frost tones.
        TableTheme(
            "ice",
            "Ice",
            light = false,
            base = 0x0B1926,
            ring = 0x172B3A,
            ink = 0xE2F6FF,
            palette =
                listOf(
                    seat("Glacier", 0x014E59, 0x01353B, 0x97EEFF),
                    seat("Fjord", 0x1C3861, 0x072241, 0x95C0FF),
                    seat("Periwinkle", 0x3D446D, 0x262E4E, 0xC8D2FF),
                    seat("Steel", 0x295875, 0x153F55, 0xDFF2FF),
                    seat("Lagoon", 0x014442, 0x002B28, 0x60DBD5),
                    seat("Frost", 0x0B3341, 0x001C26, 0x05C2F8),
                ),
            divider = 0x6395AD,
            glow = LifeTapTheme.Glow(radius = .13f, opacity = 76),
        ),
        // An analogous arc from red coals to golden flame. The deeper reds close the circle.
        TableTheme(
            "fire",
            "Fire",
            light = false,
            base = 0x23100E,
            ring = 0x381C16,
            ink = 0xFFF0D3,
            palette =
                listOf(
                    seat("Ember", 0x7F2213, 0x5C0E09, 0xFFB6A6),
                    seat("Amber", 0x843A01, 0x622600, 0xFFC16D),
                    seat("Gold", 0x6A3F00, 0x4C2900, 0xFFE483),
                    seat("Tangerine", 0x742401, 0x511200, 0xFF9A5F),
                    seat("Cinder", 0x602A27, 0x421617, 0xFFDBD7),
                    seat("Garnet", 0x5B161F, 0x3B030F, 0xFF7D84),
                ),
            divider = 0xB87552,
        ),
        // Related leaf greens, from yellow-green to the blue-green of eucalyptus.
        TableTheme(
            "grove",
            "Grove",
            light = true,
            base = 0xF4F6E9,
            ring = 0xDEE6D7,
            ink = 0x24372A,
            palette =
                listOf(
                    seat("Sage", 0xC5E1C3, 0xB4D1B1, 0x1B491A),
                    seat("Moss", 0xE1E49E, 0xD1D48A, 0x535408),
                    seat("Fern", 0xB2CB94, 0xA1BC81, 0x182407),
                    seat("Spruce", 0xB0DCCE, 0x9ECDBE, 0x01574F),
                    seat("Willow", 0xD7F4E0, 0xC6E4CF, 0x1B683E),
                    seat("Lichen", 0xD9D2AD, 0xC9C29B, 0x46350D),
                ),
            divider = 0x859782,
            pill = 0x50FFFFFF,
        ),
        // A violet to rose arc, with alternating light and deep shades.
        TableTheme(
            "dusk",
            "Dusk",
            light = false,
            base = 0x211424,
            ring = 0x342337,
            ink = 0xFCEAF6,
            palette =
                listOf(
                    seat("Iris", 0x403766, 0x282248, 0xC7BDFF),
                    seat("Rose", 0x653148, 0x461E32, 0xFFB1C7),
                    seat("Wine", 0x47213C, 0x2B0E25, 0xEA99D1),
                    seat("Orchid", 0x5E3F6A, 0x412A4E, 0xEDC8FC),
                    seat("Lilac", 0x36294A, 0x1E152F, 0xBE9FF1),
                    seat("Pearl", 0x4D3848, 0x332330, 0xFFEBFA),
                ),
            divider = 0xA37599,
        ),
        // Split complement. Petrol blue sits across from rose clay and sand, each in two values.
        TableTheme(
            "harbor",
            "Harbor",
            light = false,
            base = 0x142024,
            ring = 0x233337,
            ink = 0xFFF1D9,
            palette =
                listOf(
                    seat("Petrol", 0x1A434F, 0x072B34, 0x91DBF2),
                    seat("Sand", 0x594732, 0x3F3020, 0xFFDAB1),
                    seat("Clay", 0x503438, 0x351F23, 0xF6B2BB),
                    seat("Deep sea", 0x13323C, 0x031C22, 0x5FC0DD),
                    seat("Brass", 0x4B361C, 0x32200C, 0xEBB16C),
                    seat("Shell", 0x624C4F, 0x473538, 0xFFEDEF),
                ),
            divider = 0x928B7D,
        ),
        // A shared midnight violet ground ties the neon signs together.
        TableTheme(
            "cyberpunk",
            "Cyberpunk",
            light = false,
            base = 0x090618,
            ring = 0x1B1038,
            ink = 0xF4EDFF,
            palette =
                listOf(
                    seat("Neon cyan", 0x05354D, 0x090C27, 0x00FFF0),
                    seat("Hot pink", 0x4A0B40, 0x190725, 0xFF43BF),
                    seat("Voltage", 0x342237, 0x150D25, 0xFFF532),
                    seat("Ultraviolet", 0x321161, 0x10092A, 0xBD7BFF),
                    seat("Laser coral", 0x490F32, 0x1D0720, 0xFF6759),
                    seat("Electric blue", 0x101E61, 0x070B2A, 0x49ACFF),
                ),
            divider = 0x8452BC,
            pill = 0x70050214,
            glow = LifeTapTheme.Glow(radius = .085f, opacity = 135),
        ),
        // Strong daylight colors with dark inks, from lemon yellow through apricot to copper.
        TableTheme(
            "solar",
            "Solar",
            light = true,
            base = 0xFFF2AB,
            ring = 0xFFD561,
            ink = 0x291705,
            palette =
                listOf(
                    seat("Sunflower", 0xFFDF31, 0xFFC323, 0x2B2204),
                    seat("Persimmon", 0xFF9652, 0xFF7539, 0x501108),
                    seat("Lemon", 0xFFF88B, 0xFFE54D, 0x574000),
                    seat("Marigold", 0xFFB827, 0xFF9716, 0x542A01),
                    seat("Coral", 0xFF8B6C, 0xF9674A, 0x350E24),
                    seat("Honey", 0xFFCC65, 0xFFAE4A, 0x64350E),
                ),
            divider = 0x8F4E12,
            pill = 0x38FFFFD8,
        ),
        // Seat letters on crowns carry the source identity in place of color.
        TableTheme(
            "blackout",
            "Blackout",
            light = false,
            base = 0x000000,
            ring = 0x141414,
            ink = 0xFFFFFF,
            palette = ('A'..'F').map { seat(it.toString(), 0, 0, 0xFFFFFF) },
            divider = 0x606060,
            pill = opaque(0x141414),
            flagFill = 0x202020,
            monochrome = true,
        ),
    )
