package dev.boomgar.lifetap

import dev.boomgar.lifetap.model.Game
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTest {
    @Test
    fun previousChoicesResolveToTheirReplacementPalettes() {
        assertEquals("ice", LifeTapTheme.byId(null).id)
        assertEquals("ice", LifeTapTheme.byId("arcade").id)
        assertEquals("ice", LifeTapTheme.byId("tide").id)
        assertEquals("fire", LifeTapTheme.byId("ember").id)
        for (retired in listOf("sorbet", "fresco", "paper")) {
            assertTrue(LifeTapTheme.themes.none { it.id == retired })
            assertEquals("grove", LifeTapTheme.byId(retired).id)
        }
        assertEquals("blackout", LifeTapTheme.byId("blackout").id)
    }

    @Test
    fun everyTableUsesTheFirstColorsInTheSameOrderAsSeatsJoinAndLeave() {
        val themes = LifeTapTheme.themes
        assertEquals(themes.size, themes.map { it.id }.distinct().size)
        for (theme in themes) {
            assertEquals(theme, LifeTapTheme.byId(theme.id))
            assertEquals(Game.MAX_PLAYERS, theme.palette.size)
            val identifiers = theme.palette.map { if (theme.monochrome) it.label else it.ink }
            assertEquals(Game.MAX_PLAYERS, identifiers.distinct().size)
            var game = Game.create(Game.MIN_PLAYERS)
            fun checkSeats() {
                assertEquals(theme.palette.take(game.players.size), game.players.map(theme::tint))
            }
            checkSeats()
            repeat(Game.MAX_PLAYERS - Game.MIN_PLAYERS) {
                game = game.addPlayer()
                checkSeats()
            }
            repeat(Game.MAX_PLAYERS - Game.MIN_PLAYERS) {
                game = game.removePlayer()
                checkSeats()
            }
        }
    }

    @Test
    fun blackoutLeavesTheEntireSeatBackgroundPureBlack() {
        val blackout = LifeTapTheme.themes.single { it.id == "blackout" }
        assertTrue(blackout.monochrome)
        assertEquals(listOf("A", "B", "C", "D", "E", "F"), blackout.palette.map { it.label })
        for (tint in blackout.palette) {
            assertEquals(0xff000000.toInt(), tint.light)
            assertEquals(0xff000000.toInt(), tint.dark)
            assertEquals(0xffffffff.toInt(), tint.ink)
        }
    }

    @Test
    fun playerTextIsLegibleAcrossBothGradientStopsAndSharedControls() {
        for (theme in LifeTapTheme.themes) {
            for (tint in theme.palette) {
                for (surface in listOf(tint.light, tint.dark, theme.base, theme.ring)) {
                    val foreground = luminance(tint.ink)
                    val background = luminance(surface)
                    val ratio =
                        (maxOf(foreground, background) + .05) /
                            (minOf(foreground, background) + .05)
                    assertTrue(
                        "${theme.name} ${tint.label} on ${surface.toUInt().toString(16)} has contrast $ratio",
                        ratio >= 4.5,
                    )
                }
            }
        }
    }

    // Relative luminance of an opaque sRGB color, independent of Android's graphics runtime.
    private fun luminance(color: Int): Double {
        fun channel(shift: Int): Double {
            val x = ((color ushr shift) and 255) / 255.0
            return if (x <= .04045) x / 12.92 else ((x + .055) / 1.055).pow(2.4)
        }
        return .2126 * channel(16) + .7152 * channel(8) + .0722 * channel(0)
    }
}
