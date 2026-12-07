package dev.boomgar.lifetap

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import dev.boomgar.lifetap.model.Game
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
    fun partnerPickerCanRemoveASpecificCommanderWithoutDisablingTheTable() {
        val id = game.players.first().id
        game = game.addCommander(id)
        val partner = game.players.first().commanders.last()
        open(Panel.Commanders(id))
        ui.onNodeWithText("Remove commander 1").performClick()
        ui.runOnIdle {
            assertNull(panel)
            assertEquals(listOf(partner), game.players.first().commanders)
            assertTrue(game.players.all { it.commanders.size == 1 })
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
