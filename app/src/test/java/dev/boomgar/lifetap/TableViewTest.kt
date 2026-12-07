package dev.boomgar.lifetap

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewConfiguration
import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.model.Game
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h916dp-mdpi")
class TableViewTest {
    private var game = Game.create()
    private var panel: Panel? = null
    private val activity by lazy { Robolectric.buildActivity(Activity::class.java).setup().get() }
    private val view by lazy {
        TableView(activity, { game }, { game = it }, { panel = it }).also {
            activity.setContentView(it)
            it.layout(0, 0, 412, 916)
        }
    }

    private fun layout() = TableLayout(game, 412f, 916f)

    private fun at(action: Action, seat: Int = 0) =
        layout().seats[seat].controls.first { it.action == action }.at

    private fun send(action: Int, p: Pt) {
        val time = SystemClock.uptimeMillis()
        val e = MotionEvent.obtain(time, time, action, p.x, p.y, 0)
        view.dispatchTouchEvent(e)
        e.recycle()
    }

    private fun tap(p: Pt) {
        send(MotionEvent.ACTION_DOWN, p)
        send(MotionEvent.ACTION_UP, p)
    }

    private fun drag(from: Pt, to: Pt) {
        send(MotionEvent.ACTION_DOWN, from)
        send(MotionEvent.ACTION_MOVE, to)
        send(MotionEvent.ACTION_UP, to)
    }

    @Test
    fun tapAndHoldRespectEveryOrientationAndKeepZeroPlayable() {
        game = game.setStartingLife(0).start()
        for (angle in 0 until 360 step 15) {
            game = game.update(1) { it.copy(rotation = angle, life = 0) }
            val seat = layout().seats.first()
            val above = seat.number + Pt(0f, -24f).rotate(angle.toFloat())
            val below = seat.number + Pt(0f, 24f).rotate(angle.toFloat())
            tap(below)
            assertEquals(-1, game.players.first().life)
            tap(above)
            assertEquals(0, game.players.first().life)
            tap(above)
            assertEquals(1, game.players.first().life)
        }
    }

    @Test
    fun holdAddsTensWithoutAStraySingleAndStopsOnReleaseOrCancel() {
        game = game.start()
        val up = at(Action.UP)
        val clock = shadowOf(Looper.getMainLooper())
        send(MotionEvent.ACTION_DOWN, up)
        clock.idleFor(ViewConfiguration.getLongPressTimeout() + 10L, TimeUnit.MILLISECONDS)
        assertEquals(50, game.players.first().life)
        clock.idleFor(530, TimeUnit.MILLISECONDS)
        send(MotionEvent.ACTION_UP, up)
        clock.idleFor(1, TimeUnit.SECONDS)
        assertEquals(60, game.players.first().life)
        view.layout(0, 0, 412, 916)
        val down = at(Action.DOWN)
        send(MotionEvent.ACTION_DOWN, down)
        send(MotionEvent.ACTION_CANCEL, down)
        clock.idleFor(1, TimeUnit.SECONDS)
        assertEquals(60, game.players.first().life)
        view.layout(0, 0, 412, 916)
        send(MotionEvent.ACTION_DOWN, down)
        clock.idleFor(ViewConfiguration.getLongPressTimeout() + 10L, TimeUnit.MILLISECONDS)
        send(MotionEvent.ACTION_UP, down)
        assertEquals(50, game.players.first().life)
    }

    @Test
    fun fastDragOnMinusDoesNotDeleteASeatWithoutAnIntermediateFrame() {
        game = Game.create(4)
        val minus = layout().dividers.first { it.action == Action.REMOVE && it.ray == 2 }
        send(MotionEvent.ACTION_DOWN, minus.at)
        send(MotionEvent.ACTION_UP, Pt(380f, 558f))
        assertEquals(4, game.players.size)
        assertEquals(30f, game.angles[2])
    }

    @Test
    fun rotateAndResizeThenStartAndDragCommander() {
        game = Game.create(2)
        val pivot = layout().seats.first().number
        val rotate = at(Action.ROTATE)
        drag(rotate, pivot + (rotate - pivot).rotate(32f))
        assertEquals(210, game.players.first().rotation)
        val ray = layout().dividers.first { it.ray == 0 }
        drag(ray.at, Pt(206f, 50f))
        assertEquals(listOf(270f, 90f), game.angles)
        assertEquals(2, game.players.size)
        tap(layout().hub.at)
        assertTrue(game.playing)
        drag(at(Action.CROWN), layout().seats.last().number)
        assertEquals(
            Panel.Damage(game.players.first().commanders.first().id, game.players.last().id),
            panel,
        )
    }

    @Test
    fun twoFingersCanChangeDifferentSeatsIndependently() {
        game = game.start()
        val points = listOf(at(Action.UP, 0), at(Action.DOWN, 1))
        val now = SystemClock.uptimeMillis()
        fun event(action: Int, count: Int) {
            val properties =
                Array(count) { i ->
                    MotionEvent.PointerProperties().apply {
                        id = i
                        toolType = MotionEvent.TOOL_TYPE_FINGER
                    }
                }
            val coords =
                Array(count) { i ->
                    MotionEvent.PointerCoords().apply {
                        x = points[i].x
                        y = points[i].y
                        pressure = 1f
                        size = 1f
                    }
                }
            val e =
                MotionEvent.obtain(
                    now,
                    now,
                    action,
                    count,
                    properties,
                    coords,
                    0,
                    0,
                    1f,
                    1f,
                    0,
                    0,
                    0,
                    0,
                )
            view.dispatchTouchEvent(e)
            e.recycle()
        }
        val second = 1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT
        event(MotionEvent.ACTION_DOWN, 1)
        event(MotionEvent.ACTION_POINTER_DOWN or second, 2)
        event(MotionEvent.ACTION_POINTER_UP or second, 2)
        event(MotionEvent.ACTION_UP, 1)
        assertEquals(listOf(41, 39, 40, 40), game.players.map { it.life })
    }

    @Test
    fun inlinePresetsStayOpenWhileSteppingAndDismissOnBlankSpaceOrTheNumber() {
        game = pixelTable()
        view.layout(0, 0, 448, 997)
        val id = game.players.first().id
        val edited = TableLayout(game, 448f, 997f, editingSeat = id)
        val number = edited.seat(id).number
        val down = edited.targets.single { it.action == Action.PRESET_DOWN }.at

        tap(number)
        tap(down)
        tap(down)
        assertEquals(listOf(25, 25, 25), game.players.map { it.life })
        tap(Pt(36f, 60f))
        tap(down)
        assertEquals(25, game.startingLife)

        // A hidden sign can fall inside the number's tap area. Begin the toggle from blank space.
        tap(Pt(36f, 60f))
        tap(number)
        tap(number)
        tap(down)
        assertEquals(25, game.startingLife)
        assertNull(panel)
    }

    @Test
    fun minusImmediatelyRemovesTheClockwiseSeat() {
        val removed = game.players[2].id
        val expected = game.players.map { it.id } - removed
        tap(layout().dividers.single { it.ray == 2 && it.action == Action.REMOVE }.at)
        assertEquals(expected, game.players.map { it.id })
        assertNull(panel)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun renderReferenceBoards() {
        val dir = File("build/reports/table-preview").apply { mkdirs() }
        val painter = TablePainter()
        fun render(name: String, table: TableLayout) {
            val w = table.board.width.toInt() * 2
            val h = table.board.height.toInt() * 2
            val image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(image)
            canvas.scale(2f, 2f)
            painter.draw(canvas, table, null, null, emptyMap())
            assertNotEquals(image.getPixel(50, 100), image.getPixel(w - 74, h - 142))
            File(dir, "$name.png").outputStream().use {
                image.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            image.recycle()
        }
        for (n in 2..6) for (playing in listOf(false, true)) {
            val sample =
                Game.create(n, startingLife = if (n == 2) 20 else 40, commanders = n != 2)
                    .let { if (n == 3) it.addCommander(3) else it }
                    .let { if (playing && n > 2) it.setCounter(2, "Poison", 3) else it }
                    .copy(playing = playing)
            render("$n-$playing", TableLayout(sample, 412f, 916f))
        }
        val pixel = pixelTable()
        render(
            "pixel-t-setup",
            TableLayout(pixel, 448f, 997f, editingSeat = pixel.players.first().id),
        )
        render("pixel-t-play", TableLayout(pixel.start(), 448f, 997f))
    }
}
