package dev.boomgar.lifetap

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.boomgar.lifetap.model.Game
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GameStoreTest {
    @Test
    fun themeSurvivesReopeningWithoutTouchingTheGame() {
        val preferences =
            ApplicationProvider.getApplicationContext<Context>()
                .getSharedPreferences("appearance", Context.MODE_PRIVATE)
        val store = GameStore(preferences)
        val game = Game.create(4).start().dismissOpeningRoll().adjustLife(1, -7)
        store.save(game)
        assertEquals(LifeTapTheme.default, store.loadTheme())
        val selected = LifeTapTheme.themes.first { it != LifeTapTheme.default }
        store.saveTheme(selected)
        val reopened = GameStore(preferences)
        assertEquals(selected.id, preferences.getString("theme", null))
        assertEquals(selected, reopened.loadTheme())
        assertEquals(game.encode(), preferences.getString("game", null))
        assertEquals(game, reopened.load())
        reopened.save(game.edit())
        assertEquals(selected, reopened.loadTheme())
        preferences.edit().putString("theme", "retired").commit()
        assertEquals(LifeTapTheme.default, reopened.loadTheme())
    }

    @Test
    fun oversizedSaveIsArchivedBeforeTheActiveTableIsReplaced() {
        val preferences =
            ApplicationProvider.getApplicationContext<Context>()
                .getSharedPreferences("commanderMigration", Context.MODE_PRIVATE)
        val original =
            """{
            "players":[
                {"id":1,"color":0,"life":40,"commanders":[{"id":3},{"id":5},{"id":6},{"id":7},{"id":8}]},
                {"id":2,"color":1,"life":33,"commanders":[{"id":4}]}
            ],"angles":[]
        }"""
        preferences.edit().putString("game", original).commit()
        val store = GameStore(preferences)
        val migrated = requireNotNull(store.load())
        assertEquals(listOf(3, 5, 6, 7), migrated.players.first().commanders.map { it.id })
        assertEquals(migrated.encode(), preferences.getString("game", null))
        assertEquals(original, preferences.getString("beforeCommanderLimit", null))
        val next = migrated.start()
        store.save(next)
        assertEquals(next, store.load())
        assertEquals(original, preferences.getString("beforeCommanderLimit", null))
    }
}
