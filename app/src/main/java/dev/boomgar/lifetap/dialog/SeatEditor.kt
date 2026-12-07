package dev.boomgar.lifetap.dialog

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.boomgar.lifetap.*
import dev.boomgar.lifetap.model.*

@Composable
internal fun SeatEditor(game: Game, p: Player, save: (Game) -> Unit) {
    var life by rememberSaveable { mutableStateOf(game.startingLife.toString()) }
    var color by rememberSaveable { mutableIntStateOf(p.color) }
    var rotation by rememberSaveable { mutableIntStateOf(p.rotation) }
    var center by rememberSaveable { mutableStateOf(false) }
    val value = life.toIntOrNull()
    Heading("Seat setup")
    NumberField("Starting life for everyone", life) { life = it }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf(20, 25, 30, 40).forEach { n ->
            TextButton(onClick = { life = n.toString() }) { Text(n.toString()) }
        }
    }
    if (value != null && value != game.startingLife)
        Note("Saving will set every life total to $value.")
    palette.indices.chunked(3).forEach { group ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            group.forEach { i ->
                val tint = palette[i]
                Button(
                    onClick = { color = i },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 2.dp),
                    colors = ButtonDefaults.buttonColors(Color(tint.light), Color(tint.ink)),
                ) {
                    Text(if (i == color) "✓ ${tint.label}" else tint.label)
                }
            }
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedButton(onClick = { rotation = (rotation - 45).mod(360) }) { Text("−45°") }
        Text("$rotation°")
        OutlinedButton(onClick = { rotation = (rotation + 45).mod(360) }) { Text("+45°") }
    }
    Secondary(if (center) "✓ Recenter on save" else "Recenter number and tools") {
        center = !center
    }
    Primary("Save", value != null) {
        val table =
            if (value != null && value != game.startingLife) game.setStartingLife(value) else game
        save(
            table.update(p.id) {
                val oriented = if (rotation != p.rotation) it.withRotation(rotation) else it
                oriented.copy(
                    color = color,
                    number = if (center) Shift() else p.number,
                    tools = if (center) Shift() else p.tools,
                )
            }
        )
    }
}

@Composable
internal fun RemoveSeatEditor(game: Game, boundary: Int, finish: (Game) -> Unit) {
    Heading("Remove a seat")
    Note("Choose which side to remove. The remaining seats will be spaced evenly.")
    val n = game.players.size
    for (i in listOf((boundary + n - 1) % n, boundary)) {
        val p = game.players[i]
        SeatButton(p, game.label(p.id)) { finish(game.removePlayer(p.id)) }
    }
}
