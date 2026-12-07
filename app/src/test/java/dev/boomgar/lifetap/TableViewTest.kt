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
        game = game.setStartingLife(0).start().dismissOpeningRoll()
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
        game = game.start().dismissOpeningRoll()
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
        shadowOf(Looper.getMainLooper()).idleFor(5, TimeUnit.SECONDS)
        view.layout(0, 0, 412, 916)
        tap(layout().hub.at) // dismiss the opening result
        drag(at(Action.CROWN), layout().seats.last().number)
        assertEquals(
            Panel.Damage(game.players.first().commanders.first().id, game.players.last().id),
            panel,
        )
    }

    @Test
    fun twoFingersCanChangeDifferentSeatsIndependently() {
        game = game.start().dismissOpeningRoll()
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
    fun everySetupSeatHasPermanentSharedPresets() {
        game = pixelTable()
        tap(at(Action.PRESET_DOWN, 0))
        tap(layout().seats[1].number)
        tap(Pt(36f, 60f))
        tap(at(Action.PRESET_DOWN, 1))
        assertEquals(listOf(25, 25, 25), game.players.map { it.life })
        tap(at(Action.PRESET_UP, 2))
        assertEquals(listOf(30, 30, 30), game.players.map { it.life })
        assertNull(panel)
    }

    private fun settle() {
        shadowOf(Looper.getMainLooper()).idleFor(650, TimeUnit.MILLISECONDS)
        view.layout(0, 0, 412, 916)
    }

    private fun wheel(branch: Action? = null) =
        TableLayout(
            game,
            412f,
            916f,
            menuProgress = 1f,
            outer = branch,
            outerProgress = if (branch == null) 0f else 1f,
        )

    private fun choose(action: Action) {
        tap(wheel().menuButtons.single { it.action == action }.at)
        settle()
    }

    @Test
    fun lastCrownUsesTheBoardConfirmationAndCannotStartTheGame() {
        game = pixelTable().addCommander(2)
        val initial = game
        val ring = TableLayout(game, 412f, 916f, outer = Action.DISABLE, outerProgress = 1f)
        val yes = ring.outerButtons.single { it.action == Action.CONFIRM_DISABLE }.at
        val no = ring.outerButtons.single { it.action == Action.CANCEL }.at
        tap(at(Action.LESS))
        settle()
        assertNull(panel)
        tap(no)
        settle()
        assertEquals(initial, game)
        tap(at(Action.COMMANDERS))
        settle()
        tap(ring.hub.at)
        settle()
        assertEquals(initial, game)
        tap(at(Action.LESS))
        settle()
        drag(yes, no)
        assertEquals(initial, game)
        tap(yes)
        settle()
        assertNull(panel)
        assertEquals(initial.disableCommanders(), game)
        tap(at(Action.MORE))
        assertTrue(game.players.all { it.commanders.size == 1 })
    }

    @Test
    fun restartRequiresASeparateCheckTapAndCancelPreservesTheGame() {
        game = pixelTable().start().dismissOpeningRoll().adjustLife(1, -8)
        val initial = game
        val ring = wheel(Action.RESTART)
        val check = ring.outerButtons.single { it.action == Action.CONFIRM }.at
        val cancel = ring.outerButtons.single { it.action == Action.CANCEL }.at
        tap(ring.hub.at)
        settle()
        choose(Action.RESTART)
        assertNull(panel)
        assertEquals(initial, game)
        choose(Action.PENCIL) // dimmed
        drag(check, cancel)
        assertEquals(initial, game)
        tap(cancel)
        settle()
        assertEquals(initial, game)
        choose(Action.RESTART)
        tap(check)
        assertNull(panel)
        assertTrue(game.playing)
        assertEquals(40, game.players.first().life)
        assertEquals(initial.openingRollNumber + 1, game.openingRollNumber)
    }

    @Test
    fun pencilHasItsOwnConfirmationAndPreservesTheRunningTable() {
        game =
            pixelTable().start().dismissOpeningRoll().adjustLife(2, -4).setCounter(2, "Poison", 2)
        val initial = game
        val ring = wheel(Action.PENCIL)
        tap(ring.hub.at)
        settle()
        choose(Action.PENCIL)
        tap(ring.outerButtons.single { it.action == Action.CANCEL }.at)
        settle()
        assertEquals(initial, game)
        choose(Action.PENCIL)
        tap(ring.outerButtons.single { it.action == Action.EDIT_LAYOUT }.at)
        assertNull(panel)
        assertEquals(initial.edit(), game)
        tap(layout().hub.at)
        assertEquals(initial, game)
    }

    @Test
    fun diceReplaceOnlyTheirOwnLabelsAndOutsideTapsDismissWithoutChangingLife() {
        game = pixelTable().start().dismissOpeningRoll()
        val initial = game
        val ring = wheel(Action.DICE)
        tap(ring.hub.at)
        settle()
        choose(Action.MENU) // reserved
        choose(Action.DICE)
        fun description(t: Target): String {
            val id = t.virtualId(ring.targets.indexOf(t))
            return requireNotNull(view.accessibilityNodeProvider.createAccessibilityNodeInfo(id))
                .contentDescription
                .toString()
        }
        val d6 = ring.outerButtons.single { it.sides == 6 }
        val d20 = ring.outerButtons.single { it.sides == 20 }
        assertEquals("Roll D6", description(d6))
        tap(d6.at)
        val first = description(d6)
        assertTrue(first.matches(Regex("D6, rolled [1-6][.].*")))
        assertEquals("Roll D20", description(d20))
        tap(d20.at)
        assertEquals(first, description(d6))
        assertTrue(description(d20).contains("rolled"))
        tap(d6.at)
        assertTrue(description(d6).contains("rolled"))
        tap(Pt(40f, 70f))
        settle()
        assertNull(panel)
        assertEquals(initial, game)
        tap(ring.hub.at)
        settle()
        choose(Action.DICE)
        assertEquals("Roll D6", description(d6))
    }

    @Test
    fun rollRevealsTheSavedWinnerAndDoesNotReplayOnResume() {
        val motion = TableMotion(view, game) {}
        game = game.start()
        motion.sync(game)
        val clock = shadowOf(Looper.getMainLooper())
        repeat(8) {
            val frame = requireNotNull(motion.roll)
            assertEquals(game.players.size, frame.values.values.toSet().size)
            clock.idleFor(140, TimeUnit.MILLISECONDS)
        }
        assertEquals(RollFrame(game.openingRoll, game.openingWinnerId), motion.roll)
        clock.idleFor(2, TimeUnit.MINUTES)
        assertEquals(RollFrame(game.openingRoll, game.openingWinnerId), motion.roll)
        game = game.dismissOpeningRoll()
        motion.sync(game)
        assertNull(motion.roll)
        motion.sync(game.edit())
        motion.sync(game.edit().start())
        assertNull(motion.roll)
        motion.sync(game.newGame().start())
        assertNotNull(motion.roll)
        motion.reset()
    }

    @Test
    fun tapsDuringTheRollNeverChangeLife() {
        tap(layout().hub.at)
        val started = game
        assertNotNull(started.openingWinnerId)
        val up = at(Action.UP)
        tap(up)
        assertEquals(started, game)
        shadowOf(Looper.getMainLooper()).idleFor(4, TimeUnit.SECONDS)
        view.layout(0, 0, 412, 916)
        send(MotionEvent.ACTION_DOWN, up)
        send(MotionEvent.ACTION_CANCEL, up)
        drag(up, layout().hub.at)
        assertEquals(started, game)
        tap(up)
        assertEquals(started.dismissOpeningRoll(), game)
        tap(up)
        assertEquals(started.dismissOpeningRoll().adjustLife(started.players.first().id, 1), game)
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
        fun render(name: String, table: TableLayout, roll: RollFrame? = null) {
            val w = table.board.width.toInt() * 2
            val h = table.board.height.toInt() * 2
            val image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(image)
            canvas.scale(2f, 2f)
            painter.draw(canvas, table, null, null, emptyMap(), roll)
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
            if (playing) {
                render("$n-menu", TableLayout(sample, 412f, 916f, menuProgress = 1f))
                render(
                    "$n-dice",
                    TableLayout(
                        sample,
                        412f,
                        916f,
                        menuProgress = 1f,
                        outer = Action.DICE,
                        outerProgress = 1f,
                    ),
                )
            }
        }
        val pixel = pixelTable()
        render("pixel-t-setup", TableLayout(pixel, 448f, 997f))
        render(
            "pixel-t-disable",
            TableLayout(pixel, 448f, 997f, outer = Action.DISABLE, outerProgress = 1f),
        )
        val playing = pixel.start(kotlin.random.Random(9))
        val table = TableLayout(playing, 448f, 997f)
        render("pixel-t-play", table)
        for (branch in listOf(Action.RESTART, Action.PENCIL, Action.DICE)) {
            render(
                "pixel-t-${branch.name.lowercase()}",
                TableLayout(playing, 448f, 997f, table, 1f, branch, 1f),
            )
        }
        render(
            "pixel-t-results",
            TableLayout(
                playing,
                448f,
                997f,
                table,
                1f,
                Action.DICE,
                1f,
                mapOf(6 to 6, 10 to 9, 100 to 19),
            ),
        )
        render(
            "pixel-t-expanding",
            TableLayout(playing, 448f, 997f, table, 1f, Action.RESTART, .5f),
        )
        render("pixel-t-roll", table, RollFrame(playing.openingRoll, playing.openingWinnerId))
        for (step in 1..4) render(
            "pixel-t-menu-$step",
            TableLayout(playing, 448f, 997f, menuProgress = step / 4f),
        )
    }
}
