package ua.olex.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import ua.olex.family.ConnectedChoice
import ua.olex.family.Glyph
import ua.olex.family.PageScaffold
import ua.olex.family.Symbol
import ua.olex.family.rememberHaptics
import ua.olex.tools.math.Sos
import ua.olex.tools.math.TorchLevels

@Composable
fun TorchTool(services: ToolServices, onBack: () -> Unit) {
    val torch = services.torch
    if (torch == null) { MissingSensor("Torch", "flash", onBack); return }
    val levels = remember(torch) { TorchLevels(torch.maxLevel) }
    var on by remember { mutableStateOf(torch.isOn) }
    var chosen by remember { mutableIntStateOf(services.prefs.torchLevel.takeIf { it in 1..torch.maxLevel } ?: torch.defaultLevel) }
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var sos by remember { mutableStateOf(false) }
    val owner = LocalLifecycleOwner.current
    val haptics = rememberHaptics()
    // Follow the real torch (the tile or another app may switch it) while the page is started.
    LifecycleStartEffect(torch) {
        val subscription = torch.listen { isOn, level -> if (!sos) on = isOn; if (isOn && torch.maxLevel > 1) chosen = level }
        onStopOrDispose { subscription.close() }
    }
    // SOS runs only while the page is on screen: leaving it stops the loop and puts the torch out.
    LaunchedEffect(sos, chosen, owner) {
        if (!sos) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                while (true) for ((lit, ms) in Sos.pattern()) { if (lit) torch.on(chosen) else torch.off(); delay(ms) }
            } finally {
                torch.off()
            }
        }
    }
    TorchScreen(
        on = if (mode == 1) sos else on, levels = levels, level = chosen, mode = mode,
        onToggle = {
            haptics.confirm()
            if (mode == 1) { sos = !sos; if (!sos) on = false }
            else if (on) { on = false; torch.off() } else { on = true; torch.on(chosen) }
        },
        onLevel = { l -> chosen = l; services.prefs.torchLevel = l; if (on && mode == 0) torch.on(l) },
        onMode = { m -> if (m != mode) { sos = false; torch.off(); on = false; mode = m } },
        onBack = onBack,
    )
}

@Composable
fun TorchScreen(on: Boolean, levels: TorchLevels, level: Int, mode: Int, onToggle: () -> Unit, onLevel: (Int) -> Unit, onMode: (Int) -> Unit, onBack: () -> Unit) {
    PageScaffold("Torch", onBack) {
        ConnectedChoice(listOf("Steady", "SOS"), mode, onMode, Modifier.fillMaxWidth())
        Adaptive(visual = {
            Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                val cs = MaterialTheme.colorScheme
                Surface(onClick = onToggle, shape = CircleShape, color = if (on) cs.primary else cs.surfaceContainerHighest, modifier = Modifier.size(176.dp).semantics { contentDescription = "Torch switch" }) {
                    Box(contentAlignment = Alignment.Center) {
                        Symbol(if (on) Glyph.FLASHLIGHT_ON else Glyph.FLASHLIGHT_OFF, size = 72.dp, color = if (on) cs.onPrimary else cs.onSurfaceVariant, filled = on)
                    }
                }
            }
        }) {
            BigReading(if (on) (if (mode == 1) "SOS" else "On") else "Off", if (levels.steps > 1) "Brightness $level of ${levels.steps}" else "This phone's torch has one brightness")
            if (levels.steps > 1) {
                Slider(value = levels.positionFor(level).toFloat(), onValueChange = { onLevel(levels.levelFor(it.toDouble())) }, steps = (levels.steps - 2).coerceAtLeast(0), modifier = Modifier.fillMaxWidth())
            }
            AccuracyNote(if (mode == 1) "SOS flashes three short, three long, three short, and stops when you leave this page." else "The torch stays on when you leave this page. The Quick Settings tile switches it off.")
        }
    }
}
