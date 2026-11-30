package ua.olex.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ua.olex.family.Accent
import ua.olex.family.AccentDisc
import ua.olex.family.Glyph
import ua.olex.family.PageScaffold
import ua.olex.family.UiTokens
import ua.olex.family.cardPress
import ua.olex.family.rememberHaptics

/** Every tool on the home grid. Tools that are not built yet are not listed. */
enum class ToolId(val id: String, val title: String, val summary: String, val glyph: Glyph, val accent: Accent) {
    Measure("measure", "Measure", "Distance, height and area with AR", Glyph.STRAIGHTEN, Accent.APPS),
    Level("level", "Level", "Bubble level, flat or on its edge", Glyph.ARCHITECTURE, Accent.APPS),
    Angle("angle", "Angle", "Slope of an edge, with a zero", Glyph.SQUARE_FOOT, Accent.APPS),
    Compass("compass", "Compass", "Heading, true north optional", Glyph.EXPLORE, Accent.CONNECTION),
    Metal("metal", "Metal", "Finds iron and steel nearby", Glyph.RADAR, Accent.CONNECTION),
    Sound("sound", "Sound", "Approximate dB(A), 60 second graph", Glyph.MIC, Accent.STORAGE),
    Light("light", "Light", "Lux, average and peak", Glyph.LIGHT_MODE, Accent.STORAGE),
    Torch("torch", "Torch", "Real brightness steps, SOS", Glyph.FLASHLIGHT_ON, Accent.DISPLAY),
    Magnifier("magnifier", "Magnifier", "Zoom, freeze, high contrast", Glyph.ZOOM_IN, Accent.DISPLAY),
    Sensors("sensors", "Sensors", "Every sensor with live values", Glyph.SENSORS, Accent.SYSTEM),
}

/** Two columns of large tiles. Each tile is one tool; the grid never reorders while it is visible. */
@Composable
fun HomeScreen(onOpen: (ToolId) -> Unit) {
    PageScaffold("Tools", onBack = null) {
        ToolId.entries.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { ToolTile(it, { onOpen(it) }, Modifier.weight(1f).fillMaxHeight()) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ToolTile(tool: ToolId, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    Surface(onClick = { haptics.tick(); onClick() }, shape = RoundedCornerShape(UiTokens.outerCorner), color = ua.olex.family.Surfaces.card,
        modifier = modifier.heightIn(min = 168.dp).cardPress()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            AccentDisc(tool.glyph, tool.accent, size = 56.dp)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tool.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(tool.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** A tool whose sensor this phone does not have: one empty page, nothing to try. */
@Composable
fun MissingSensor(title: String, what: String, onBack: () -> Unit) {
    PageScaffold(title, onBack) {
        ua.olex.family.EmptyState(Glyph.SENSORS, "No $what sensor", "This phone does not have it, so $title cannot work here.")
    }
}
