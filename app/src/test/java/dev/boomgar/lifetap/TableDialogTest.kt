package dev.boomgar.lifetap

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import dev.boomgar.lifetap.model.Game
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    private fun open(initial: Panel) {
        panel = initial
        ui.setContent {
            MaterialTheme {
                panel?.let { route ->
                    key(route) { TableDialog(route, game, { game = it }, { panel = it }) }
                }
            }
        }
    }

    @Test
    fun returningToSetupLeavesZeroLifePlayable() {
        val first = game.players.first()
        game = game.adjustLife(first.id, -40).start()
        val prior = game
        open(Panel.Rematch)
        ui.onNodeWithText("Edit layout").performClick()
        ui.runOnIdle {
            assertNull(panel)
            assertEquals(false, game.playing)
            assertEquals(0, game.players.first().life)
            assertEquals(prior, game.start())
            assertEquals(1, game.start().adjustLife(first.id, 1).players.first().life)
        }
    }

    @Test
    fun confirmingRestartResetsLifeAndRollsAgain() {
        game = game.start().adjustLife(1, -10)
        val prior = game
        open(Panel.Rematch)
        ui.runOnIdle { assertEquals(prior, game) }
        ui.onNodeWithText("Start new game").performClick()
        ui.runOnIdle {
            assertNull(panel)
            assertEquals(true, game.playing)
            assertEquals(game.startingLife, game.players.first().life)
            assertEquals(prior.openingRollNumber + 1, game.openingRollNumber)
            assertEquals(game.players.size, game.openingRoll.size)
        }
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

    @Test
    fun pinningAnotherCounterPreservesBothAcrossRestart() {
        val id = game.players.first().id
        game = game.setCounter(id, "Energy", 5)
        open(Panel.Counters(id))
        ui.onNodeWithText("Poison").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Increase Poison").performClick()
        ui.onNodeWithText("Show on seat").performClick()
        ui.runOnIdle {
            val restored = Game.decode(game.encode()).players.first()
            assertEquals("Poison", restored.visibleCounter)
            assertEquals(mapOf("Energy" to 5, "Poison" to 1), restored.counters)
        }
    }
}
