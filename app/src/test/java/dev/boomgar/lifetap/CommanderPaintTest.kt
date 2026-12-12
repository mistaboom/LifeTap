package dev.boomgar.lifetap

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import dev.boomgar.lifetap.LifeTapTheme.Board
import dev.boomgar.lifetap.LifeTapTheme.Damage
import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.geometry.direction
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
    private val Target.iconCenter
        get() = at + Pt(-extension, 0f).rotate(angle)

    private val Target.numberCenter
        get() = at + Pt(extension, 0f).rotate(angle)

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

    private fun render(table: TableLayout, radii: FloatArray? = null) =
        Bitmap.createBitmap(448, 997, Bitmap.Config.ARGB_8888).also {
            painter.draw(Canvas(it), table, emptyMap(), cornerRadii = radii)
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
    fun onlyTheReceivingSliceFadesInABridgeWidthOutlineInsideTheScreen() {
        val game = Game.create(2).start().dismissOpeningRoll()
        val owner = game.players.first()
        val source = owner.commanders.single().id
        val ink = LifeTapTheme.default.tint(owner).ink
        val radius = 50f
        val radii = FloatArray(8) { radius }
        val before = render(layout(game), radii)
        val midway = render(layout(game, source, .5f), radii)
        val active = render(layout(game, source), radii)
        val inset = Board.highlightInset
        val half = Board.highlightWidth / 2f
        // Scan inward from the left edge, well away from either player's tools.
        val stripe = (0 until 20).filter { active.getPixel(it, 760) == ink }
        val expected = (inset - half).toInt() until (inset + half).toInt()
        assertEquals(expected.toList(), stripe)
        assertNotEquals(ink, active.getPixel(inset.toInt(), 240))
        fun green(image: Bitmap) = Color.green(image.getPixel(inset.toInt(), 760))
        assertTrue(green(before) < green(midway))
        assertTrue(green(midway) < green(active))

        // The offset follows the actual bottom-right arc, including both tangent points.
        val corner = Pt(active.width - radius, active.height - radius)
        for (angle in 0..90 step 5) {
            val point = corner + direction(angle.toFloat()) * (radius - inset)
            assertEquals(
                "Missing arc at $angle degrees",
                ink,
                active.getPixel(point.x.toInt(), point.y.toInt()),
            )
        }
        listOf(before, midway, active).forEach { it.recycle() }
    }

    @Test
    fun outlineRunsParallelToASlantedDividerOnTheReceivingSide() {
        val game = Game.create(3).start().dismissOpeningRoll()
        val owner = game.players.first()
        val table = layout(game, owner.commanders.single().id)
        val image = render(table)
        val center = table.board.center
        val ray = table.board.ends[1] - center
        val normal = Pt(-ray.y, ray.x) * (1f / ray.length())
        for (fraction in listOf(.5f, .7f, .9f)) {
            val divider = center + ray * fraction
            val point = divider + normal * Board.highlightInset
            assertEquals(
                LifeTapTheme.default.tint(owner).ink,
                image.getPixel(point.x.toInt(), point.y.toInt()),
            )
            assertNotEquals(
                LifeTapTheme.default.tint(owner).ink,
                image.getPixel(divider.x.toInt(), divider.y.toInt()),
            )
        }
        image.recycle()
    }

    @Test
    fun straightConnectionsReachEachLifePillInItsHighlightColor() {
        val game = Game.create(4).start().dismissOpeningRoll()
        val owner = game.players.first()
        val table = layout(game, owner.commanders.single().id)
        val image = render(table)
        val source = requireNotNull(table.damageSource)
        val color = LifeTapTheme.default.tint(owner).ink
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
            val ink = LifeTapTheme.default.tint(game.players.first { it.id == crown.id }).ink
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
    fun bothStacksAndEveryCounterFlagFadeAwayAndReturn() {
        val start =
            Game.create(2)
                .setCounter(2, "Poison", 3)
                .setCounter(2, "Energy", 2)
                .start()
                .dismissOpeningRoll()
        val source = start.players.first().commanders.single().id
        val game = start.setDamage(source, 2, 4)
        val normal = layout(game)
        val linked = layout(game, source)
        val before = render(normal)
        val midway = render(layout(game, source, Damage.fadeToolsBy / 2f))
        val active = render(linked)
        val restored = render(normal)
        val actions = setOf(Action.COUNTERS, Action.COUNTER_VALUE)
        assertFalse(linked.targets.any { it.action in actions })
        val counters = normal.targets.filter { it.action in actions }
        assertEquals(4, counters.size)
        for (counter in counters) {
            // Once hidden, only the gentle background gradient should remain.
            fun contrast(image: Bitmap): Int {
                val colors = image.colors(counter.numberCenter, counter.radius * .7f).keys
                return colors.maxOf { Color.green(it) } - colors.minOf { Color.green(it) }
            }
            assertTrue(contrast(before) > contrast(midway))
            assertTrue(contrast(midway) > contrast(active))
            assertTrue(contrast(active) < 10)
        }
        assertTrue(before.sameAs(restored))
        listOf(before, midway, active, restored).forEach { it.recycle() }
    }

    @Test
    fun damageFlagsStayVisibleAndOnlyPositiveTotalsRemainAfterClosing() {
        val start = Game.create(3).start().dismissOpeningRoll()
        val owner = start.players.first()
        val source = owner.commanders.single().id
        val game = start.setDamage(source, 2, 4)
        val linked = layout(game, source)
        val closed = layout(game)
        for (table in listOf(linked, closed)) {
            val image = render(table)
            val flags = table.targets.filter { it.action == Action.DAMAGE_TOTAL }
            val expected = if (table == linked) setOf(2, 3) else setOf(2)
            assertEquals(expected, flags.map { it.id }.toSet())
            for (flag in flags) {
                val fill = image.colors(flag.iconCenter, flag.radius * .8f).maxBy { it.value }.key
                assertEquals(LifeTapTheme.default.tint(owner).ink, fill)
                assertTrue(
                    LifeTapTheme.default.tint(owner).ink in
                        image.colors(flag.numberCenter, flag.radius * .7f)
                )
            }
            image.recycle()
        }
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
            val row = table.seats.last().controls
            val badges =
                row.filter { it.action == Action.DAMAGE_TOTAL }.associateBy { it.commander }
            assertEquals(setOf(first.id, second.id), badges.keys)
            val fills = badges.mapValues { (_, badge) ->
                image.colors(badge.iconCenter, badge.radius * .8f).maxBy { it.value }.key
            }
            assertEquals(LifeTapTheme.default.tint(owner).ink, fills[first.id])
            assertEquals(LifeTapTheme.default.base, fills[second.id])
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
                .drawCircle(badge.numberCenter.x, badge.numberCenter.y, badge.radius + 1f, Paint())
            assertTrue("Only the damage value should change", image.sameAs(updated))
            image.recycle()
            updated.recycle()
        }
    }
}
