package ua.olex.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ua.olex.family.RollingNumber
import ua.olex.family.rememberHaptics

/** The big reading of a tool: rolling digits centred, a caption under it. */
@Composable
fun BigReading(value: String, caption: String?, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        RollingNumber(value, MaterialTheme.typography.displayLarge, color = MaterialTheme.colorScheme.onSurface)
        if (caption != null) Text(caption, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

/** The one honest line under a reading: how far to trust it. */
@Composable
fun AccuracyNote(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, outlined: Boolean = false, enabled: Boolean = true) {
    val haptics = rememberHaptics()
    val click = { haptics.tick(); onClick() }
    if (outlined) OutlinedButton(onClick = click, modifier = modifier, enabled = enabled, shapes = ButtonDefaults.shapes()) { Text(label) }
    else FilledTonalButton(onClick = click, modifier = modifier, enabled = enabled, shapes = ButtonDefaults.shapes()) { Text(label) }
}
