package dev.boomgar.lifetap

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.model.Game
import java.io.File
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BlackoutPaintTest {
    private val theme = LifeTapTheme.byId("blackout")
    private val painter = TablePainter()
    private val width = 448f
    private val height = 997f
    private val scale = 2f
    private val setup = Game.create(4).addCommander(1).setCounter(3, "Poison", 2)
    private val first = setup.players[0].commanders[0].id
    private val partner = setup.players[0].commanders[1].id
    private val secondSeat = setup.players[1].commanders.single().id
    private val game =
        setup
            .start()
            .dismissOpeningRoll()
            .dealDamage(first, 3, 4)
            .dealDamage(partner, 3, 2)
            .dealDamage(secondSeat, 3, 7)
            .dealDamage(first, 4, 3)

    private fun render(table: TableLayout): Bitmap {
        val image =
            Bitmap.createBitmap(
                (width * scale).roundToInt(),
                (height * scale).roundToInt(),
                Bitmap.Config.ARGB_8888,
            )
        val corners = FloatArray(8) { 115f / 2.25f }
        val canvas = Canvas(image)
        canvas.scale(scale, scale)
        canvas.clipPath(
            Path().apply { addRoundRect(0f, 0f, width, height, corners, Path.Direction.CW) }
        )
        painter.draw(canvas, table, emptyMap(), cornerRadii = corners)
        return image
    }

    @Test
    fun boardsAndActionRingsUseOnlyShadesOfGray() {
        // The theme picker deliberately previews the other palettes in their own colors.
        val layouts =
            listOf(
                TableLayout(setup, width, height, theme = theme),
                TableLayout(game, width, height, theme = theme),
                TableLayout(
                    game,
                    width,
                    height,
                    menuProgress = 1f,
                    outer = Action.PENCIL,
                    outerProgress = 1f,
                    theme = theme,
                ),
                TableLayout(
                    game,
                    width,
                    height,
                    menuProgress = 1f,
                    outer = Action.DICE,
                    outerProgress = 1f,
                    dieResult = DieResult(6, 6),
                    theme = theme,
                ),
                TableLayout(
                    game,
                    width,
                    height,
                    counterMenu = CounterMenu(3),
                    outerProgress = 1f,
                    theme = theme,
                ),
                TableLayout(
                    game,
                    width,
                    height,
                    damageCommander = partner,
                    damageProgress = 1f,
                    theme = theme,
                ),
            )
        for (layout in layouts) {
            val image = render(layout)
            try {
                val row = IntArray(image.width)
                for (y in 0 until image.height) {
                    image.getPixels(row, 0, image.width, 0, y, image.width, 1)
                    val x = row.indexOfFirst {
                        Color.red(it) != Color.green(it) || Color.green(it) != Color.blue(it)
                    }
                    if (x >= 0)
                        throw AssertionError(
                            "Colored pixel at ($x, $y) in ${layout.outer}: ${row[x].toUInt().toString(16)}"
                        )
                }
            } finally {
                image.recycle()
            }
        }
    }

    @Test
    fun seatIdentityChangesTheCrownAndItsDamageMarkEvenWithIdenticalWhiteInk() {
        val table = TableLayout(game, width, height, theme = theme)
        // Swap only the source slots. The marks stay at exactly the same position, scale and
        // orientation, so a pixel difference inside each disk must come from the seat identifier.
        val swapped = game.update(1) { it.copy(color = 1) }.update(2) { it.copy(color = 0) }
        assertEquals(theme.tint(game.players[0]).ink, theme.tint(game.players[1]).ink)
        val original = render(table)
        val changed = render(TableLayout(swapped, width, height, theme = theme))
        try {
            val dir = File("build/reports/table-preview").apply { mkdirs() }
            val output = File(dir, "blackout-damage.png")
            output.outputStream().use { original.compress(Bitmap.CompressFormat.PNG, 100, it) }
            for (id in listOf(first, partner, secondSeat)) {
                val crown = table.targets.single { it.action == Action.CROWN && it.commander == id }
                val flag =
                    table.seat(3).controls.single {
                        it.action == Action.DAMAGE_TOTAL && it.commander == id
                    }
                for (mark in listOf(crown, flag)) {
                    val center = mark.at + Pt(-mark.extension, 0f).rotate(mark.angle)
                    val x = (center.x * scale).roundToInt()
                    val y = (center.y * scale).roundToInt()
                    val radius = (mark.radius * scale * .8f).roundToInt()
                    var differences = 0
                    var white = 0
                    var black = 0
                    for (dx in -radius..radius) for (dy in -radius..radius) {
                        if (dx * dx + dy * dy > radius * radius) continue
                        val pixel = original.getPixel(x + dx, y + dy)
                        if (pixel != changed.getPixel(x + dx, y + dy)) differences++
                        if (pixel == Color.WHITE) white++
                        if (pixel == Color.BLACK) black++
                    }
                    assertTrue("Missing source identifier on $mark", differences > 0)
                    assertEquals(
                        "Only the partner should have an inverted disk",
                        id == partner,
                        black > white,
                    )
                }
            }
        } finally {
            original.recycle()
            changed.recycle()
        }
    }
}
