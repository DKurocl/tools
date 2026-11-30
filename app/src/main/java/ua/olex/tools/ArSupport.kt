package ua.olex.tools

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.google.ar.core.ArCoreApk
import kotlinx.coroutines.delay
import ua.olex.family.EmptyState
import ua.olex.family.Glyph
import ua.olex.family.PageScaffold

/** What the Measure tool can do on this phone, from ARCore's availability. */
enum class ArState { Checking, Ready, NotInstalled, TooOld, NotSupported, Unknown }

fun ArCoreApk.Availability.toArState(): ArState = when (this) {
    ArCoreApk.Availability.SUPPORTED_INSTALLED -> ArState.Ready
    ArCoreApk.Availability.SUPPORTED_NOT_INSTALLED -> ArState.NotInstalled
    ArCoreApk.Availability.SUPPORTED_APK_TOO_OLD -> ArState.TooOld
    ArCoreApk.Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE -> ArState.NotSupported
    ArCoreApk.Availability.UNKNOWN_CHECKING -> ArState.Checking
    else -> ArState.Unknown
}

/** Checks ARCore, again each time the page resumes (the owner may have just installed it from the store). */
@Composable
fun rememberArState(): State<ArState> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(ArState.Checking) }
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { resumes++; onPauseOrDispose { } }
    LaunchedEffect(resumes) {
        if (resumes == 0) return@LaunchedEffect
        // The first answer can be "still checking": ask again until ARCore has decided.
        repeat(50) {
            val next = runCatching { ArCoreApk.getInstance().checkAvailability(context).toArState() }.getOrDefault(ArState.Unknown)
            state.value = next
            if (next != ArState.Checking) return@LaunchedEffect
            delay(200)
        }
        state.value = ArState.Unknown
    }
    return state
}

/** The one page for every case where AR cannot start: what is wrong, and the store page when that helps. */
@Composable
fun ArUnavailablePage(state: ArState, onBack: () -> Unit) {
    val context = LocalContext.current
    val openStore = {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.ar.core")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    PageScaffold("Measure", onBack) {
        when (state) {
            ArState.NotInstalled -> EmptyState(Glyph.VIEW_IN_AR, "Google Play Services for AR is missing",
                "Measure needs it for motion tracking. It is a small app from Google.", action = "Open Google Play", onAction = openStore)
            ArState.TooOld -> EmptyState(Glyph.VIEW_IN_AR, "Google Play Services for AR is out of date",
                "Update it, then come back to Measure.", action = "Open Google Play", onAction = openStore)
            ArState.NotSupported -> EmptyState(Glyph.VIEW_IN_AR, "This phone does not support AR", "ARCore cannot run here, so Measure cannot work.")
            ArState.Checking -> EmptyState(Glyph.VIEW_IN_AR, "Checking AR support", "This takes a moment.")
            else -> EmptyState(Glyph.VIEW_IN_AR, "AR support could not be checked", "Close Measure and open it again.")
        }
    }
}
