package dev.boomgar.lifetap.dialog

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.boomgar.lifetap.*
import dev.boomgar.lifetap.model.*

@Composable
internal fun Heading(text: String) = Text(text, style = MaterialTheme.typography.titleLarge)

@Composable
internal fun Note(text: String) =
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

@Composable
internal fun Primary(label: String, enabled: Boolean = true, click: () -> Unit) {
    Button(onClick = click, modifier = Modifier.fillMaxWidth(), enabled = enabled) { Text(label) }
}

@Composable
internal fun Secondary(label: String, enabled: Boolean = true, click: () -> Unit) {
    FilledTonalButton(onClick = click, modifier = Modifier.fillMaxWidth(), enabled = enabled) {
        Text(label)
    }
}

@Composable
internal fun SeatButton(p: Player, label: String, click: () -> Unit) {
    Button(
        onClick = click,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(Color(p.tint.light), Color(p.tint.ink)),
    ) {
        Text(label)
    }
}

@Composable
internal fun Stepper(value: Int, label: String, change: (Int) -> Unit) {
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
internal fun NumberField(label: String, value: String, change: (String) -> Unit) {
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
