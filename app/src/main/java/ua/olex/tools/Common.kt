package ua.olex.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ua.olex.family.ButtonKind
import ua.olex.family.FamilyButton

@Composable
fun BigReading(value: String, caption: String?, modifier: Modifier = Modifier) =
    ua.olex.family.FamilyReading(value, caption, modifier)

/** The one honest line under a reading: how far to trust it. */
@Composable
fun AccuracyNote(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
}

/** Keeps the protected AR screen's call signature while delegating its actions to the shared button. */
@Composable
fun ToolButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, outlined: Boolean = false, enabled: Boolean = true) {
    FamilyButton(label, onClick, modifier, kind = if (outlined) ButtonKind.OUTLINED else ButtonKind.TONAL, enabled = enabled)
}

/**
 * Portrait: the visual, then the controls, one under the other. Landscape (the phone on its side):
 * the visual on the left and the controls on the right, so nothing needs a long scroll. [visual] is
 * told which one it is, for pictures whose shape should follow.
 */
@Composable
fun ColumnScope.Adaptive(visual: @Composable (landscape: Boolean) -> Unit, controls: @Composable ColumnScope.() -> Unit) {
    val window = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    val landscape = window.width > window.height
    if (landscape) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { visual(true) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), content = controls)
        }
    } else {
        visual(false)
        controls()
    }
}
