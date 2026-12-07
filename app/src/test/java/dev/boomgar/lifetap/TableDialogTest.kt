package dev.boomgar.lifetap

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import dev.boomgar.lifetap.model.Game
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class TableDialogTest {
    @get:Rule val ui = createComposeRule()
    private var game by mutableStateOf(Game.create())
    private var panel by mutableStateOf<Panel?>(null)
    private var theme by mutableStateOf(LifeTapTheme.default)

    private fun open(initial: Panel) {
        panel = initial
        ui.setContent {
            LifeTapTheme(theme) {
                panel?.let { route ->
                    key(route) { TableDialog(route, game, { game = it }, { panel = it }) }
                }
            }
        }
    }

    @Test
    fun commanderEditorsUseTheCurrentSeatLabels() {
        val owner = game.players.first()
        val target = game.players.last()
        val source = owner.commanders.single().id
        open(Panel.CommanderInfo(owner.id, source))
        for (palette in LifeTapTheme.themes) {
            ui.runOnIdle { theme = palette }
            ui.onNodeWithText(palette.label(game, owner.id) + "  /  Commander").assertExists()
            ui.onNodeWithText(palette.label(game, target.id) + "    0").assertExists()
        }
        ui.runOnIdle { panel = Panel.Damage(source, target.id) }
        ui.onNodeWithText(theme.label(game, target.id), substring = true).assertExists()
    }

    @Test
    fun damageAndCorrectionHaveDifferentEffectsOnLife() {
        val source = game.players.first().commanders.single().id
        val target = game.players.last().id
        game = game.start()
        open(Panel.Damage(source, target))
        ui.onNode(hasSetTextAction()).performTextReplacement("7")
        ui.onNodeWithText("Record and subtract life").performClick()
        ui.runOnIdle {
            assertEquals(33, game.players.last().life)
            assertEquals(7, game.players.first().commanders.single().damage[target])
            panel = Panel.Damage(source, target, correction = true)
        }
        ui.onNode(hasSetTextAction()).performTextReplacement("4")
        ui.onNodeWithText("Save total").performClick()
        ui.runOnIdle {
            assertEquals(33, game.players.last().life)
            assertEquals(4, game.players.first().commanders.single().damage[target])
        }
    }
}
