package ua.olex.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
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

/**
 * Portrait: the visual, then the controls, one under the other. Landscape (the phone on its side):
 * the visual on the left and the controls on the right, so nothing needs a long scroll. [visual] is
 * told which one it is, for pictures whose shape should follow.
 */
@Composable
fun ColumnScope.Adaptive(visual: @Composable (landscape: Boolean) -> Unit, controls: @Composable ColumnScope.() -> Unit) {
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val landscape = configuration.screenWidthDp > configuration.screenHeightDp
    if (landscape) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { visual(true) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), content = controls)
        }
    } else {
        visual(false)
        controls()
    }
}
