package dev.boomgar.lifetap.dialog

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.boomgar.lifetap.*
import dev.boomgar.lifetap.model.*

private fun commanderLabel(p: Player, id: Int): String {
    val number = p.commanders.indexOfFirst { it.id == id } + 1
    return if (p.commanders.size == 1) "Commander" else "Commander $number"
}

@Composable
internal fun DisableCommanders(game: Game, finish: (Game) -> Unit) {
    Heading("Turn off commanders?")
    Note("This removes every crown, including partners, and clears commander damage and tax.")
    Primary("Remove all commanders") { finish(game.disableCommanders()) }
}

@Composable
internal fun CommanderList(game: Game, p: Player, finish: (Game) -> Unit, show: (Panel) -> Unit) {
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
        Primary(if (p.commanders.isEmpty()) "Enable for everyone" else "Add commander") {
            finish(game.addCommander(p.id))
        }
    }
}

@Composable
internal fun CommanderEditor(
    game: Game,
    p: Player,
    commanderId: Int,
    change: (Game) -> Unit,
    show: (Panel) -> Unit,
) {
    val c = p.commanders.first { it.id == commanderId }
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

@Composable
internal fun DamageEditor(game: Game, panel: Panel.Damage, finish: (Game) -> Unit) {
    val p = game.players.first { owner -> owner.commanders.any { it.id == panel.commander } }
    val c = p.commanders.first { it.id == panel.commander }
    val previous = c.damage[panel.target] ?: 0
    Heading(if (panel.correction) "Correct total" else "Combat damage")
    Note("${game.label(p.id)}  /  ${commanderLabel(p, c.id)}  →  ${game.label(panel.target)}")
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
