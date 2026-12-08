package dev.boomgar.lifetap

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.withSave
import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.model.Game
import java.io.File
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemePaintTest {
    private val boardWidth = 448f
    private val boardHeight = 997f
    private val scale = 2f
    private val radii = FloatArray(8) { 115f / 2.25f }
    private val painter = TablePainter()
    private val dir = File("build/reports/table-preview").apply { mkdirs() }

    private fun render(name: String, table: TableLayout, check: (Bitmap) -> Unit = {}) {
        val image =
            Bitmap.createBitmap(
                (boardWidth * scale).roundToInt(),
                (boardHeight * scale).roundToInt(),
                Bitmap.Config.ARGB_8888,
            )
        try {
            val canvas = Canvas(image)
            canvas.scale(scale, scale)
            canvas.clipPath(
                Path().apply {
                    addRoundRect(0f, 0f, boardWidth, boardHeight, radii, Path.Direction.CW)
                }
            )
            painter.draw(canvas, table, emptyMap(), cornerRadii = radii)
            File(dir, "theme-${table.theme.id}-$name.png").outputStream().use {
                image.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            check(image)
        } finally {
            image.recycle()
        }
    }

    private fun Bitmap.pixel(point: Pt) =
        getPixel((point.x * scale).roundToInt(), (point.y * scale).roundToInt())

    private fun Bitmap.containsInk(point: Pt, radius: Float, ink: Int): Boolean {
        val size = (radius * scale * 2).roundToInt()
        val pixels = IntArray(size * size)
        val x = (point.x * scale).roundToInt() - size / 2
        val y = (point.y * scale).roundToInt() - size / 2
        getPixels(pixels, 0, size, x, y, size, size)
        return ink in pixels
    }

    @Test
    fun menuUsesPaletteInksAndKeepsOnlyTheSelectedActionBright() {
        val game = Game.create(4).start().dismissOpeningRoll()
        for (theme in LifeTapTheme.themes) {
            val menu = TableLayout(game, boardWidth, boardHeight, menuProgress = 1f, theme = theme)
            val inks = menu.menuButtons.map { theme.actionInk(it.action) }
            assertTrue(inks.all { ink -> theme.palette.any { it.ink == ink } })
            assertEquals(if (theme.monochrome) 1 else inks.size, inks.distinct().size)
            render("menu", menu) { image ->
                for (button in menu.menuButtons) assertTrue(
                    image.containsInk(button.at, 16f, theme.actionInk(button.action))
                )
            }
            val edit =
                TableLayout(
                    game,
                    boardWidth,
                    boardHeight,
                    menuProgress = 1f,
                    outer = Action.PENCIL,
                    outerProgress = 1f,
                    theme = theme,
                )
            render("edit", edit) { image ->
                for (button in edit.menuButtons) assertEquals(
                    "${theme.name} ${button.action}",
                    button.action == edit.outer,
                    image.containsInk(button.at, 16f, theme.actionInk(button.action)),
                )
            }
        }
    }

    @Test
    fun renderThemeComparisons() {
        compare("themes", Game.create(6).start().dismissOpeningRoll(), LifeTapTheme.themes)
        val setup = Game.create(4).addCommander(1)
        val (first, partner) = setup.players.first().commanders
        val game =
            setup
                .start()
                .dismissOpeningRoll()
                .dealDamage(first.id, 2, 7)
                .dealDamage(partner.id, 3, 4)
                .setCounter(4, "Poison", 2)
        compare(
            "theme-trio",
            game,
            listOf("cyberpunk", "solar", "blackout").map(LifeTapTheme::byId),
        )
    }

    private fun compare(name: String, game: Game, themes: List<TableTheme>) {
        val gap = 24f
        val title = 82f
        val columns = minOf(4, themes.size)
        val rows = (themes.size + columns - 1) / columns
        val image =
            Bitmap.createBitmap(
                ((boardWidth + gap) * columns + gap).roundToInt(),
                ((boardHeight + title + gap) * rows).roundToInt(),
                Bitmap.Config.ARGB_8888,
            )
        val canvas = Canvas(image)
        canvas.drawColor(0xff1b1c21.toInt())
        val text =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = LifeTapTheme.Text.face
                color = Color.WHITE
                textSize = 36f
                textAlign = Paint.Align.CENTER
            }
        themes.forEachIndexed { i, theme ->
            canvas.withSave {
                translate(
                    gap + (i % columns) * (boardWidth + gap),
                    title + (i / columns) * (boardHeight + title + gap),
                )
                drawText(theme.name, boardWidth / 2f, -26f, text)
                clipPath(
                    Path().apply {
                        addRoundRect(0f, 0f, boardWidth, boardHeight, radii, Path.Direction.CW)
                    }
                )
                painter.draw(
                    this,
                    TableLayout(game, boardWidth, boardHeight, theme = theme),
                    emptyMap(),
                    cornerRadii = radii,
                )
            }
        }
        File(dir, "$name.png").outputStream().use {
            image.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        image.recycle()
    }

    @Test
    fun switchingThemesRecolorsTheSameSeatsHubAndDamageFlags() {
        for (count in Game.MIN_PLAYERS..Game.MAX_PLAYERS) {
            val setup = Game.create(count)
            val source = setup.players.first().commanders.single().id
            val game =
                setup
                    .start()
                    .dismissOpeningRoll()
                    .adjustCommanderLife(source, 2, -7)
                    .setCounter(2, "Poison", 3)
            var previous: TableLayout? = null
            for (theme in LifeTapTheme.themes) {
                val table = TableLayout(game, boardWidth, boardHeight, previous, theme = theme)
                previous = table
                render(count.toString(), table) { image ->
                    assertEquals(theme.base, image.pixel(table.hub.at + Pt(0f, 20f)))
                    table.seats.forEachIndexed { i, seat ->
                        assertTrue(
                            "Wrong life color for ${theme.name}, seat ${i + 1} of $count",
                            image.containsInk(seat.number, seat.size * .35f, theme.palette[i].ink),
                        )
                    }
                    val damage = table.seat(2).controls.single { it.action == Action.DAMAGE_TOTAL }
                    val crown = damage.at + Pt(-damage.extension, 0f).rotate(damage.angle)
                    assertTrue(
                        image.containsInk(crown, damage.radius * .6f, theme.palette.first().ink)
                    )
                    if (theme.id == "blackout" && count == 2) {
                        val divider = table.board.center - Pt(145f, 0f)
                        assertEquals(Color.BLACK, image.pixel(divider - Pt(0f, 20f)))
                        assertEquals(Color.BLACK, image.pixel(divider + Pt(0f, 20f)))
                        assertNotEquals(Color.BLACK, image.pixel(divider))
                    }
                }
                if (count != 4) continue
                render("setup", TableLayout(setup, boardWidth, boardHeight, theme = theme))
                for (state in listOf(setup, game)) {
                    val picker =
                        TableLayout(
                            state,
                            boardWidth,
                            boardHeight,
                            menuProgress = if (state.playing) 1f else 0f,
                            outer = Action.THEMES,
                            outerProgress = 1f,
                            theme = theme,
                        )
                    render(if (state.playing) "picker" else "setup-picker", picker)
                }
            }
        }
    }
}
