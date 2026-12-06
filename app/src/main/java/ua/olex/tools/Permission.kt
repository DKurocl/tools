package ua.olex.tools

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import ua.olex.family.EmptyState
import ua.olex.family.Glyph
import ua.olex.family.PageScaffold

/** Re-read the actual grant whenever Settings returns control to this activity. */
@Composable
internal fun permissionState(permission: String): androidx.compose.runtime.MutableState<Boolean> {
    val context = LocalContext.current
    fun allowed() = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    val state = remember(context, permission) { mutableStateOf(allowed()) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { state.value = allowed() }
    return state
}

/** What a tool shows when its permission is not granted: one empty page with one action. */
@Composable
fun PermissionPage(title: String, glyph: Glyph, heading: String, line: String, askLabel: String, denied: Boolean, onAsk: () -> Unit, onSettings: () -> Unit, onBack: () -> Unit) {
    PageScaffold(title, onBack) {
        EmptyState(glyph, heading, if (denied) "Access was refused. You can allow it in the app's settings." else line,
            action = if (denied) "Open settings" else askLabel, onAction = if (denied) onSettings else onAsk)
    }
}

/**
 * Shows [content] when [permission] is granted; otherwise the permission page. The system dialog is
 * asked from the button, never on its own, and after a refusal the button opens the app's settings.
 */
@Composable
fun PermissionGate(permission: String, title: String, glyph: Glyph, heading: String, line: String, askLabel: String = "Allow", onBack: () -> Unit, content: @Composable () -> Unit) {
    val context = LocalContext.current
    var granted by permissionState(permission)
    var denied by androidx.compose.runtime.saveable.rememberSaveable(permission) { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> granted = ok; denied = !ok }
    if (granted) content()
    else PermissionPage(title, glyph, heading, line, askLabel, denied, onAsk = { launcher.launch(permission) }, onSettings = {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }, onBack = onBack)
}
