package dev.boomgar.lifetap

import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.model.Game
import org.junit.Assert.*
import org.junit.Test

class CommanderLayoutTest {
    @Test
    fun linkedPillsAndTapDirectionsFollowEveryAttackerWithoutChangingTheLayout() {
        for (n in 2..6) {
            val game = (if (n == 3) pixelTable() else Game.create(n)).start().dismissOpeningRoll()
            val original = TableLayout(game, 448f, 997f)
            for (owner in game.players) {
                val id = owner.commanders.single().id
                val linked =
                    TableLayout(
                        game,
                        448f,
                        997f,
                        original,
                        damageCommander = id,
                        damageProgress = 1f,
                    )
                assertEquals(original.seats, linked.normalSeats)
                for ((index, seat) in linked.seats.withIndex()) {
                    assertEquals(owner.rotation.toFloat(), seat.rotation)
                    if (owner.id == game.players[index].id) {
                        assertNull(linked.scorePills[index])
                        assertEquals(linked.damageSource, linked.hit(seat.number))
                        continue
                    }
                    val pill = requireNotNull(linked.scorePills[index])
                    val toward = pill.center - linked.board.center
                    val gap = toward.length() - pill.extent(toward * (1f / toward.length()))
                    assertTrue("Space for the damage total", gap >= 50f)
                    val tally = linked.board.center + toward * (.60f * gap / toward.length())
                    assertEquals(Action.BACKGROUND, linked.hit(tally).action)
                    for (sign in seat.controls) {
                        assertTrue(pill.contains(sign.at))
                        assertEquals(sign, linked.hit(sign.at))
                        val side = if (sign.action == Action.UP) -1f else 1f
                        assertEquals(
                            sign,
                            linked.hit(seat.number + Pt(0f, side * 10f).rotate(seat.rotation)),
                        )
                        assertEquals(id, sign.commander)
                    }
                }
            }
        }
    }
}
