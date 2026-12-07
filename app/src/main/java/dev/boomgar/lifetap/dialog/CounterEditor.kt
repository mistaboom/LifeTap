package dev.boomgar.lifetap.dialog

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.boomgar.lifetap.*
import dev.boomgar.lifetap.model.*

@Composable
internal fun CounterList(game: Game, p: Player, show: (Panel) -> Unit) {
    Heading("Counters  /  ${game.label(p.id)}")
    p.counters.forEach { (key, value) ->
        Secondary("$key    $value" + if (p.visibleCounter == key) "    •" else "") {
            show(Panel.Count(p.id, key))
        }
    }
    Primary("Custom counter") { show(Panel.Custom(p.id)) }
    CounterCatalog.builtIns
        .map { it.key }
        .filterNot { it in p.counters }
        .chunked(2)
        .forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { key ->
                    Box(Modifier.weight(1f)) {
                        Secondary(key) { show(Panel.Count(p.id, key)) }
                    }
                }
            }
        }
}

@Composable
internal fun CounterEditor(game: Game, p: Player, key: String, finish: (Game) -> Unit) {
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

@Composable
internal fun CustomCounterEditor(id: Int, show: (Panel) -> Unit) {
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
        show(Panel.Count(id, key.trim()))
    }
}
