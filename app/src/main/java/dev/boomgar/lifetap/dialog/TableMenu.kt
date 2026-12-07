package dev.boomgar.lifetap.dialog

import androidx.compose.runtime.Composable
import dev.boomgar.lifetap.Panel
import dev.boomgar.lifetap.model.Game

@Composable
internal fun TableMenu(game: Game, finish: (Game) -> Unit, show: (Panel) -> Unit) {
    Heading("Table")
    Secondary("Edit layout") { finish(game.edit()) }
    Secondary("New game") { show(Panel.Rematch) }
    Secondary("How to play") { show(Panel.Help) }
}

@Composable
internal fun Rematch(game: Game, finish: (Game) -> Unit) {
    Heading("Start a fresh game?")
    Note(
        "Keep the layout and start everyone at ${game.startingLife}. This clears counters, commander damage and tax."
    )
    Primary("Start new game") { finish(game.newGame().start()) }
}

@Composable
internal fun TableHelp() {
    Heading("Arrange the table")
    Note(
        "Tap any number to reveal the starting life controls. Each step changes the starting total for everyone."
    )
    Note(
        "Tap the rotation arrow for 45° or drag it in 15° steps. Drag a divider or its controls to snap the boundary into place."
    )
    Note(
        "Tap + on a divider to insert a seat. Tap − to remove the seat immediately clockwise of the divider."
    )
    Note(
        "Use + and − on a crown to change that seat’s commanders. Removing the last crown from one seat turns them off everywhere."
    )
    Heading("Play")
    Note(
        "Tap above your number to gain 1 or below it to lose 1. Hold to repeat in tens. These zones turn with your number. Zero stays playable."
    )
    Note(
        "Drag a crown onto a seat to record combat damage. Tap the crown for damage totals and tax. Tap the layers to track counters."
    )
}
