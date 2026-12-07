package dev.boomgar.lifetap

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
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
    private fun layout(
        game: Game,
        source: Int? = null,
        progress: Float = if (source == null) 0f else 1f,
    ) =
        TableLayout(
            game,
            448f,
            997f,
            damageCommander = source,
            damageProgress = progress,
        )

    private val painter = TablePainter()

    private fun render(table: TableLayout) =
        Bitmap.createBitmap(448, 997, Bitmap.Config.ARGB_8888).also {
            painter.draw(Canvas(it), table, emptyMap())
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
    fun straightConnectionsReachEachLifePillInItsHighlightColor() {
        val game = Game.create(4).start().dismissOpeningRoll()
        val owner = game.players.first()
        val table = layout(game, owner.commanders.single().id)
        val image = render(table)
        val source = requireNotNull(table.damageSource)
        val color = owner.tint.ink
        assertEquals(3, table.scorePills.filterNotNull().size)
        for ((index, pill) in table.scorePills.withIndex()) {
            if (pill == null) continue
            // Sample the entire exposed segment. A bend through the hub, or a line
            // that stops at the receiving crown, would miss points before the pill.
            val chord = pill.center - source.at
            val unit = chord * (1f / chord.length())
            var distance = source.radius + 6f
            assertFalse(pill.contains(source.at + unit * distance))
            while (distance < chord.length()) {
                val point = source.at + unit * distance
                if (pill.contains(point)) break
                assertTrue(
                    "Missing direct line to seat $index at $point",
                    color in image.colors(point, 2f),
                )
                distance += 3f
            }
            val fill = image.colors(pill.center, table.seats[index].size * .46f)
            assertEquals(
                "Linked pill should use the line color",
                color,
                fill.maxBy { it.value }.key,
            )
        }
        image.recycle()
    }

    @Test
    fun receivingCrownAndUnselectedPartnerFadeAndReturn() {
        val game = Game.create(2).addCommander(1).start().dismissOpeningRoll()
        val source = game.players.first().commanders.last().id
        val normal = layout(game)
        val before = render(normal)
        val midway = render(layout(game, source, .15f))
        val active = render(layout(game, source))
        val restored = render(normal)
        val fading = normal.targets.filter { it.action == Action.CROWN && it.commander != source }
        assertEquals(2, fading.size)
        for (crown in fading) {
            val ink = game.players.first { it.id == crown.id }.tint.ink
            // Both unselected crowns are filled with their owner's light color.
            // Their average brightness falls as the darker board shows through.
            fun brightness(image: Bitmap): Double {
                val pixels = image.colors(crown.at, crown.radius * .8f)
                return pixels.entries.sumOf { (c, n) ->
                    n.toDouble() * (Color.red(c) + Color.green(c) + Color.blue(c))
                } / pixels.values.sum()
            }
            assertTrue(ink in before.colors(crown.at, crown.radius * .8f))
            assertTrue(brightness(before) > brightness(midway))
            assertTrue(brightness(midway) > brightness(active))
            assertFalse(ink in active.colors(crown.at, crown.radius * .8f))
        }
        assertTrue("Closing damage mode should restore both crowns", before.sameAs(restored))
        listOf(before, midway, active, restored).forEach { it.recycle() }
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
