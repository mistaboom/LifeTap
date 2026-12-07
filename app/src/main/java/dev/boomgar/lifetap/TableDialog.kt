package dev.boomgar.lifetap

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.boomgar.lifetap.model.*

private val counterTypes =
    listOf(
        "Poison",
        "Energy",
        "Experience",
        "Radiation",
        "Tickets",
        "Acorns",
        "Speed",
        "Ring",
        "Storm",
    )

@Composable
fun TableDialog(panel: Panel, game: Game, change: (Game) -> Unit, show: (Panel?) -> Unit) {
    fun finish(next: Game) {
        change(next)
        show(null)
    }
    fun seat(id: Int) = game.players.first { it.id == id }
    fun owner(commander: Int) = game.players.first { p -> p.commanders.any { it.id == commander } }
    fun commanderLabel(p: Player, id: Int): String {
        val number = p.commanders.indexOfFirst { it.id == id } + 1
        return if (p.commanders.size == 1) "Commander" else "Commander $number"
    }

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
                    Panel.Menu -> {
                        Heading("Table")
                        Secondary("Edit layout") { finish(game.edit()) }
                        Secondary("New game") { show(Panel.Rematch) }
                        Secondary("How to play") { show(Panel.Help) }
                    }
                    Panel.Rematch -> {
                        Heading("Start a fresh game?")
                        Note(
                            "Keep the layout and start everyone at ${game.startingLife}. This clears counters, commander damage and tax."
                        )
                        Primary("Start new game") { finish(game.newGame().start()) }
                    }
                    Panel.Help -> {
                        Heading("Arrange the table")
                        Note(
                            "Tap a number to set starting life or change its color. Drag the number or its tools to move them."
                        )
                        Note(
                            "Tap the rotation arrow for 45° or drag it in 15° steps. Drag a divider or its controls to snap the boundary into place."
                        )
                        Note(
                            "Use + and − on a divider to change seats. On a crown they change commanders. Removing the last crown from one seat turns them off everywhere."
                        )
                        Heading("Play")
                        Note(
                            "Tap above your number to gain 1 or below it to lose 1. Hold to repeat in tens. These zones turn with your number. Zero stays playable."
                        )
                        Note(
                            "Drag a crown onto a seat to record combat damage. Tap the crown for damage totals and tax. Tap the layers to track counters."
                        )
                    }
                    is Panel.Seat -> SeatEditor(game, seat(panel.id), ::finish)
                    is Panel.Remove -> {
                        Heading("Remove a seat")
                        Note(
                            "Choose which side to remove. The remaining seats will be spaced evenly."
                        )
                        val n = game.players.size
                        for (i in listOf((panel.index + n - 1) % n, panel.index)) {
                            val p = game.players[i]
                            SeatButton(p, game.label(p.id)) { finish(game.removePlayer(p.id)) }
                        }
                    }
                    Panel.Disable -> {
                        Heading("Turn off commanders?")
                        Note(
                            "This removes every crown, including partners, and clears commander damage and tax."
                        )
                        Primary("Remove all commanders") { finish(game.disableCommanders()) }
                    }
                    is Panel.Commanders -> {
                        val p = seat(panel.id)
                        Heading(game.label(p.id))
                        p.commanders.forEachIndexed { index, c ->
                            val label = commanderLabel(p, c.id)
                            if (game.playing) {
                                Secondary("$label   ·   Tax +${c.tax}") {
                                    show(Panel.CommanderInfo(p.id, c.id))
                                }
                            } else {
                                Secondary("Remove " + label.lowercase()) {
                                    if (p.commanders.size == 1) show(Panel.Disable)
                                    else finish(game.removeCommander(p.id, index))
                                }
                            }
                        }
                        if (!game.playing) {
                            Primary(
                                if (p.commanders.isEmpty()) "Enable for everyone"
                                else "Add commander"
                            ) {
                                finish(game.addCommander(p.id))
                            }
                        }
                    }
                    is Panel.CommanderInfo -> {
                        val p = seat(panel.id)
                        val c = p.commanders.first { it.id == panel.commander }
                        Heading("${game.label(p.id)}  /  ${commanderLabel(p, c.id)}")
                        Note("Command zone casts   ·   Next tax +${c.tax}")
                        Stepper(c.casts, "casts") { change(game.setCasts(c.id, it)) }
                        Heading("Combat damage")
                        Note("Tap a seat to deal damage or edit its running total.")
                        game.players.forEach { target ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) {
                                    SeatButton(
                                        target,
                                        "${game.label(target.id)}    ${c.damage[target.id] ?: 0}",
                                    ) {
                                        show(Panel.Damage(c.id, target.id))
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        show(Panel.Damage(c.id, target.id, correction = true))
                                    }
                                ) {
                                    Text("Edit")
                                }
                            }
                        }
                    }
                    is Panel.Damage -> {
                        val p = owner(panel.commander)
                        val c = p.commanders.first { it.id == panel.commander }
                        val previous = c.damage[panel.target] ?: 0
                        Heading(if (panel.correction) "Correct total" else "Combat damage")
                        Note(
                            "${game.label(p.id)}  /  ${commanderLabel(p, c.id)}  →  ${game.label(panel.target)}"
                        )
                        var entry by rememberSaveable {
                            mutableStateOf(if (panel.correction) previous.toString() else "")
                        }
                        val amount = entry.toIntOrNull()
                        NumberField(
                            if (panel.correction) "Total received" else "Damage dealt",
                            entry,
                        ) {
                            entry = it
                        }
                        if (panel.correction) {
                            Note("Life stays unchanged.")
                            Primary("Save total", amount != null) {
                                finish(game.setDamage(c.id, panel.target, entry.toInt()))
                            }
                        } else {
                            Note("Already dealt to this seat   ·   $previous")
                            Primary("Record and subtract life", amount != null && amount > 0) {
                                finish(game.dealDamage(c.id, panel.target, entry.toInt()))
                            }
                            Secondary("Record damage only", amount != null && amount > 0) {
                                finish(
                                    game.dealDamage(
                                        c.id,
                                        panel.target,
                                        entry.toInt(),
                                        subtractLife = false,
                                    )
                                )
                            }
                        }
                    }
                    is Panel.Counters -> {
                        val p = seat(panel.id)
                        Heading("Counters  /  ${game.label(p.id)}")
                        p.counters.forEach { (key, value) ->
                            Secondary(
                                "$key    $value" + if (p.visibleCounter == key) "    •" else ""
                            ) {
                                show(Panel.Count(p.id, key))
                            }
                        }
                        Primary("Custom counter") { show(Panel.Custom(p.id)) }
                        (counterTypes - p.counters.keys).chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { key ->
                                    Box(Modifier.weight(1f)) {
                                        Secondary(key) { show(Panel.Count(p.id, key)) }
                                    }
                                }
                            }
                        }
                    }
                    is Panel.Count -> {
                        val p = seat(panel.id)
                        val key = panel.key
                        var count by rememberSaveable { mutableIntStateOf(p.counters[key] ?: 0) }
                        Heading(key)
                        Stepper(count, key) { count = it }
                        Primary(if (p.visibleCounter == key) "Save" else "Show on seat") {
                            finish(
                                game.setCounter(p.id, key, count).update(p.id) {
                                    it.copy(pinned = key)
                                }
                            )
                        }
                        if (p.visibleCounter != null && p.visibleCounter != key) {
                            Secondary("Save without pinning") {
                                finish(game.setCounter(p.id, key, count))
                            }
                        }
                        if (key in p.counters) {
                            Secondary("Remove counter") { finish(game.setCounter(p.id, key, null)) }
                        }
                    }
                    is Panel.Custom -> {
                        Heading("Custom counter")
                        var key by rememberSaveable { mutableStateOf("") }
                        OutlinedTextField(
                            value = key,
                            onValueChange = { key = it.take(24) },
                            label = { Text("Label") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Primary("Continue", key.isNotBlank()) {
                            show(Panel.Count(panel.id, key.trim()))
                        }
                    }
                }
                TextButton(onClick = { show(null) }, modifier = Modifier.align(Alignment.End)) {
                    Text("Close")
                }
            }
        }
    }
}

@Composable
private fun SeatEditor(game: Game, p: Player, save: (Game) -> Unit) {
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
                it.copy(
                    color = color,
                    rotation = rotation,
                    number = if (center) Shift() else p.number,
                    tools = if (center) Shift() else p.tools,
                )
            }
        )
    }
}

@Composable
private fun Heading(text: String) = Text(text, style = MaterialTheme.typography.titleLarge)

@Composable
private fun Note(text: String) =
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

@Composable
private fun Primary(label: String, enabled: Boolean = true, click: () -> Unit) {
    Button(onClick = click, modifier = Modifier.fillMaxWidth(), enabled = enabled) { Text(label) }
}

@Composable
private fun Secondary(label: String, enabled: Boolean = true, click: () -> Unit) {
    FilledTonalButton(onClick = click, modifier = Modifier.fillMaxWidth(), enabled = enabled) {
        Text(label)
    }
}

@Composable
private fun SeatButton(p: Player, label: String, click: () -> Unit) {
    Button(
        onClick = click,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(Color(p.tint.light), Color(p.tint.ink)),
    ) {
        Text(label)
    }
}

@Composable
private fun Stepper(value: Int, label: String, change: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        OutlinedButton(
            onClick = { change(value - 1) },
            enabled = value > 0,
            modifier = Modifier.semantics { contentDescription = "Decrease $label" },
        ) {
            Text("−")
        }
        Text(
            value.toString(),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(4.dp),
        )
        OutlinedButton(
            onClick = { change(value + 1) },
            enabled = value < Int.MAX_VALUE,
            modifier = Modifier.semantics { contentDescription = "Increase $label" },
        ) {
            Text("+")
        }
    }
}

@Composable
private fun NumberField(label: String, value: String, change: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = {
            if (it.isEmpty() || (it.all(Char::isDigit) && it.toIntOrNull() != null)) change(it)
        },
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}
