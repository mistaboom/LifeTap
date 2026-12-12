package dev.boomgar.lifetap

import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import dev.boomgar.lifetap.model.Game

/** Single local save slot. The board and its editors never need to know where it lives. */
internal class GameStore(private val preferences: SharedPreferences) {
    // Save appearance separately so changing the palette never rewrites the active game.
    fun loadTheme(): TableTheme = LifeTapTheme.byId(preferences.getString("theme", null))

    fun saveTheme(theme: TableTheme) = preferences.edit { putString("theme", theme.id) }

    fun loadPreferences(): TablePreferences {
        val defaults = TablePreferences()
        return TablePreferences(
            rotateCommanderTotals =
                preferences.getBoolean("rotateCommanderTotals", defaults.rotateCommanderTotals),
            rollForFirst = preferences.getBoolean("rollForFirst", defaults.rollForFirst),
        )
    }

    fun savePreferences(options: TablePreferences) = preferences.edit {
        putBoolean("rotateCommanderTotals", options.rotateCommanderTotals)
        putBoolean("rollForFirst", options.rollForFirst)
    }

    fun load(): Game? {
        val saved = preferences.getString("game", null) ?: return null
        return try {
            Game.decode(saved) { migrated ->
                // Archive the full original in the same write that replaces the active table.
                preferences.edit {
                    putString("beforeCommanderLimit", saved)
                    putString("game", migrated.encode())
                }
            }
        } catch (invalid: IllegalArgumentException) {
            preferences.edit { putString("unreadable", saved) }
            Log.w("LifeTap", "Could not restore table", invalid)
            null
        }
    }

    fun save(game: Game) = preferences.edit { putString("game", game.encode()) }
}
