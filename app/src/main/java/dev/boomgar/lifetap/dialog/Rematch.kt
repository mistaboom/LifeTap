package dev.boomgar.lifetap.dialog

import androidx.compose.runtime.Composable
import dev.boomgar.lifetap.model.Game

@Composable
internal fun Rematch(game: Game, finish: (Game) -> Unit) {
    Heading("Start a fresh game?")
    Note(
        "Keep the layout, reset life to ${game.startingLife} and roll again. A new game clears counters, commander damage and tax."
    )
    Primary("Start new game") { finish(game.newGame().start()) }
    Secondary("Edit layout") { finish(game.edit()) }
}
