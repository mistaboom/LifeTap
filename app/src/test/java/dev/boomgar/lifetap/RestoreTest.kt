package dev.boomgar.lifetap

import android.content.Context
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.model.Game
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h916dp-mdpi")
class RestoreTest {
    private fun tap(view: View, point: Pt) {
        val density = view.resources.displayMetrics.density
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(0, 0, action, point.x * density, point.y * density, 0)
            view.dispatchTouchEvent(event)
            event.recycle()
        }
    }

    private fun table(view: View): TableView? {
        if (view is TableView) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) table(view.getChildAt(i))?.let {
                return it
            }
        }
        return null
    }

    @Test
    fun preferencesSurviveRecreationWithoutRewritingTheGameOrTheme() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("table", Context.MODE_PRIVATE)
        val game = Game.create(2).start().dismissOpeningRoll().adjustLife(1, -5)
        val store = GameStore(prefs)
        store.save(game)
        store.saveTheme(LifeTapTheme.themes.last())
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val clock = shadowOf(Looper.getMainLooper())
        clock.idle()
        val view = requireNotNull(table(controller.get().window.decorView))
        val density = view.resources.displayMetrics.density
        val ring = TableLayout(
            game,
            view.width / density,
            view.height / density,
            menuProgress = 1f,
            outer = Action.PREFERENCES,
            outerProgress = 1f,
        )
        assertEquals(TablePreferences(), view.preferences)
        tap(view, ring.hub.at)
        clock.idleFor(400, TimeUnit.MILLISECONDS)
        tap(view, ring.menuButtons.single { it.action == Action.PREFERENCES }.at)
        clock.idleFor(400, TimeUnit.MILLISECONDS)
        ring.outerButtons.forEach { tap(view, it.at) }
        val disabled = TablePreferences(rotateCommanderTotals = false, rollForFirst = false)
        assertEquals(disabled, store.loadPreferences())
        controller.recreate()
        clock.idle()
        val restored = requireNotNull(table(controller.get().window.decorView))
        assertEquals(disabled, restored.preferences)
        assertEquals(LifeTapTheme.themes.last(), restored.theme)
        assertEquals(game.encode(), prefs.getString("game", null))
        controller.pause().stop().destroy()
    }

    @Test
    fun comparingThemesKeepsTheRingOpenAndRestoresOnlyTheLastChoiceAlongsideTheSameGame() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("table", Context.MODE_PRIVATE)
        val game =
            Game.create(3)
                .start()
                .dismissOpeningRoll()
                .adjustLife(1, -7)
                .adjustCounter(2, "Poison", 3)
        val store = GameStore(prefs)
        store.save(game)
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val clock = shadowOf(Looper.getMainLooper())
        clock.idle()
        val view = requireNotNull(table(controller.get().window.decorView))
        val density = view.resources.displayMetrics.density
        val picker =
            TableLayout(
                game,
                view.width / density,
                view.height / density,
                menuProgress = 1f,
                outer = Action.THEMES,
                outerProgress = 1f,
            )
        tap(view, picker.hub.at)
        clock.idleFor(400, TimeUnit.MILLISECONDS)
        tap(view, picker.menuButtons.single { it.action == Action.THEMES }.at)
        clock.idleFor(400, TimeUnit.MILLISECONDS)
        for (id in listOf("cyberpunk", "blackout")) {
            tap(view, picker.outerButtons.single { it.key == id }.at)
            clock.idleFor(400, TimeUnit.MILLISECONDS)
            assertEquals(id, view.theme.id)
            assertEquals(id, store.loadTheme().id)
            assertEquals(game, store.load())
        }
        controller.recreate()
        clock.idle()
        val restored = requireNotNull(table(controller.get().window.decorView))
        assertEquals("blackout", restored.theme.id)
        assertEquals(game, store.load())
        controller.pause().stop().destroy()
    }

    @Test
    fun startSavesTheOutcomeBeforeRevealAndBackClosesTheWheel() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("table", Context.MODE_PRIVATE)
        val initial = Game.create(3)
        prefs.edit().putString("game", initial.encode()).commit()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val clock = shadowOf(Looper.getMainLooper())
        clock.idle()
        var view = requireNotNull(table(controller.get().window.decorView))
        val density = view.resources.displayMetrics.density
        val layout = TableLayout(initial, view.width / density, view.height / density)
        tap(view, layout.hub.at)
        fun saved() = Game.decode(requireNotNull(prefs.getString("game", null)))
        val playing = saved()
        assertTrue(playing.playing && playing.openingWinnerId != null)
        clock.idleFor(4, TimeUnit.SECONDS)
        controller.recreate()
        clock.idle()
        view = requireNotNull(table(controller.get().window.decorView))
        assertTrue(saved().showOpeningRoll)
        tap(view, layout.hub.at)
        assertEquals(playing.dismissOpeningRoll(), saved())
        tap(view, layout.hub.at)
        clock.idleFor(400, TimeUnit.MILLISECONDS)
        controller.get().onBackPressedDispatcher.onBackPressed()
        clock.idleFor(400, TimeUnit.MILLISECONDS)
        val board = TableLayout(playing, view.width / density, view.height / density)
        tap(view, board.seats.first().controls.first { it.action == Action.UP }.at)
        assertEquals(playing.dismissOpeningRoll().adjustLife(1, 1), saved())
        controller.pause().stop().destroy()
    }

    @Test
    fun backLeavesCommanderModeAndDamageSurvivesReopeningWithOriginalFacing() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("table", Context.MODE_PRIVATE)
        val initial = Game.create(2).start().dismissOpeningRoll()
        prefs.edit().putString("game", initial.encode()).commit()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val clock = shadowOf(Looper.getMainLooper())
        clock.idle()
        val view = requireNotNull(table(controller.get().window.decorView))
        val density = view.resources.displayMetrics.density
        val commander = initial.players.first().commanders.single().id
        val linked =
            TableLayout(
                initial,
                view.width / density,
                view.height / density,
                damageCommander = commander,
                damageProgress = 1f,
            )
        tap(view, requireNotNull(linked.damageSource).at)
        clock.idleFor(500, TimeUnit.MILLISECONDS)
        val down = linked.targets.single { it.action == Action.DOWN }.at
        tap(view, down)
        val damaged = initial.adjustCommanderLife(commander, 2, -1)
        fun saved() = Game.decode(requireNotNull(prefs.getString("game", null)))
        assertEquals(damaged, saved())
        controller.get().onBackPressedDispatcher.onBackPressed()
        clock.idleFor(500, TimeUnit.MILLISECONDS)
        // The same spot is now above this player's own number.
        tap(view, down)
        assertEquals(damaged.adjustLife(2, 1), saved())
        controller.recreate()
        clock.idle()
        tap(requireNotNull(table(controller.get().window.decorView)), down)
        assertEquals(damaged.adjustLife(2, 2), saved())
        controller.pause().stop().destroy()
    }

    @Test
    fun activityRestoresAndContinuesTheSameGame() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("table", Context.MODE_PRIVATE)
        val initial = Game.create(2).start().dismissOpeningRoll().adjustLife(1, -40)
        prefs.edit().putString("game", initial.encode()).commit()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        repeat(2) { step ->
            shadowOf(Looper.getMainLooper()).idle()
            val view = requireNotNull(table(controller.get().window.decorView))
            assertTrue(view.width > 0 && view.height > 0)
            val density = view.resources.displayMetrics.density
            val layout = TableLayout(initial, view.width / density, view.height / density)
            val up = layout.seats.first().controls.first { it.action == Action.UP }.at
            tap(view, up)
            val saved = Game.decode(requireNotNull(prefs.getString("game", null)))
            assertEquals(initial.adjustLife(1, step + 1), saved)
            assertEquals(initial.openingRoll, saved.openingRoll)
            assertEquals(initial.openingRollNumber, saved.openingRollNumber)
            if (step == 0) controller.recreate()
        }
        controller.pause().stop().destroy()
    }
}
