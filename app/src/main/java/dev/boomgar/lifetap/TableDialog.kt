package dev.boomgar.lifetap

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.boomgar.lifetap.dialog.*
import dev.boomgar.lifetap.model.Game

@Composable
fun TableDialog(panel: Panel, game: Game, change: (Game) -> Unit, show: (Panel?) -> Unit) {
    fun finish(next: Game) {
        change(next)
        show(null)
    }
    fun seat(id: Int) = game.players.first { it.id == id }

    // One responsive width keeps editable fields stable across dialog measurement passes.
    Dialog(
        onDismissRequest = { show(null) },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(0.90f),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (panel) {
                    Panel.Menu -> TableMenu(game, ::finish, show)
                    Panel.Rematch -> Rematch(game, ::finish)
                    Panel.Help -> TableHelp()
                    is Panel.Seat -> SeatEditor(game, seat(panel.id), ::finish)
                    is Panel.Remove -> RemoveSeatEditor(game, panel.index, ::finish)
                    Panel.Disable -> DisableCommanders(game, ::finish)
                    is Panel.Commanders -> CommanderList(game, seat(panel.id), ::finish, show)
                    is Panel.CommanderInfo ->
                        CommanderEditor(game, seat(panel.id), panel.commander, change, show)
                    is Panel.Damage -> DamageEditor(game, panel, ::finish)
                    is Panel.Counters -> CounterList(game, seat(panel.id), show)
                    is Panel.Count -> CounterEditor(game, seat(panel.id), panel.key, ::finish)
                    is Panel.Custom -> CustomCounterEditor(panel.id, show)
                }
                TextButton(onClick = { show(null) }, modifier = Modifier.align(Alignment.End)) {
                    Text("Close")
                }
            }
        }
    }
}
