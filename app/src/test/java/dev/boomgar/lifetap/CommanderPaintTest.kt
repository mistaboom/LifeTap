package dev.boomgar.lifetap

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.model.Game
import kotlin.math.roundToInt
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CommanderPaintTest {
    private fun layout(game: Game, source: Int? = null) =
        TableLayout(
            game,
            448f,
            997f,
            damageCommander = source,
            damageProgress = if (source == null) 0f else 1f,
        )

    private fun render(table: TableLayout) =
        Bitmap.createBitmap(448, 997, Bitmap.Config.ARGB_8888).also {
            TablePainter().draw(Canvas(it), table, emptyMap())
        }

    private fun Bitmap.colors(center: Pt, radius: Float): Map<Int, Int> {
        val r = radius.roundToInt()
        val samples = buildList {
            for (dx in -r..r) for (dy in -r..r) {
                if (dx * dx + dy * dy <= r * r)
                    add(getPixel(center.x.roundToInt() + dx, center.y.roundToInt() + dy))
            }
        }
        return samples.groupingBy { it }.eachCount()
    }

    @Test
    fun everyCrownConnectsDirectlyAndThePillMatchesItsLine() {
        // The two neighboring crowns are off the hub diagonal. Routing through the hub
        // would leave a gap along each of those straight connections.
        val game = Game.create(4).start().dismissOpeningRoll()
        val owner = game.players.first()
        val table = layout(game, owner.commanders.single().id)
        val image = render(table)
        val source = requireNotNull(table.damageSource)
        val color = owner.tint.ink
        assertEquals(3, table.receivingCrowns.size)
        for (recipient in table.receivingCrowns) {
            val chord = recipient.at - source.at
            val unit = chord * (1f / chord.length())
            val start = source.at + unit * source.radius
            val end = recipient.at - unit * recipient.radius
            for (part in listOf(.25f, .75f)) {
                val point = start + (end - start) * part
                assertTrue(
                    "Missing direct line to seat ${recipient.id}",
                    color in image.colors(point, 2f),
                )
            }
            val seat = table.seat(recipient.id)
            val fill = image.colors(seat.number, seat.size * .46f)
            assertEquals(
                "Linked pill should use the line color",
                color,
                fill.maxBy { it.value }.key,
            )
        }
        image.recycle()
    }

    @Test
    fun partnerTotalsMatchTheirCrownsAndOnlyTheCornerNumberChanges() {
        val start =
            Game.create(2).addCommander(1).setCounter(2, "Poison", 3).start().dismissOpeningRoll()
        val owner = start.players.first()
        val (first, second) = owner.commanders
        val game = start.setDamage(first.id, 2, 3).setDamage(second.id, 2, 7)
        for (source in listOf(null, second.id)) {
            val table = layout(game, source)
            val image = render(table)
            val row = table.normalSeats.last().controls
            val badges =
                row.filter { it.action == Action.DAMAGE_TOTAL }.associateBy { it.commander }
            assertEquals(setOf(first.id, second.id), badges.keys)
            val counter = row.single { it.action == Action.COUNTERS }
            val fills = badges.mapValues { (_, badge) ->
                assertTrue((badge.at - counter.at).length() < 130f)
                image.colors(badge.at, badge.radius * .8f).maxBy { it.value }.key
            }
            assertEquals(owner.tint.ink, fills[first.id])
            assertNotEquals(fills[first.id], fills[second.id])
            if (source == null) {
                for (crown in
                    table.normalSeats.first().controls.filter { it.action == Action.CROWN }) {
                    assertEquals(
                        fills[crown.commander],
                        image.colors(crown.at, crown.radius * .8f).maxBy { it.value }.key,
                    )
                }
            }
            // Correct only the ledger. With life unchanged, no pixels on a bridge or
            // elsewhere on the board should change when the tally goes from 7 to 8.
            val updated = render(layout(game.setDamage(second.id, 2, 8), source))
            assertFalse(image.sameAs(updated))
            val badge = badges.getValue(second.id)
            for (bitmap in listOf(image, updated)) Canvas(bitmap)
                .drawCircle(badge.at.x, badge.at.y, badge.radius + 1f, Paint())
            assertTrue("Damage should appear only beside counters", image.sameAs(updated))
            image.recycle()
            updated.recycle()
        }
    }
}
