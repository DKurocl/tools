package ua.olex.tools

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import ua.olex.family.FamilyTheme
import ua.olex.family.RevealState
import ua.olex.family.SplashHandoff
import ua.olex.family.splashReveal

/** The one activity: the home grid and the tools, all drawn from the :family kit. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val reveal = RevealState(start = if (savedInstanceState == null) 0f else 1f)
        SplashHandoff.install(this, reveal)
        window.decorView.postDelayed({ if (reveal.value < 1f) reveal.value = 1f }, 1500)
        val prefs = ToolPrefs(this)
        setContent {
            FamilyTheme {
                val sensors = rememberToolSensors()
                Box(Modifier.splashReveal(reveal)) { ToolsApp(sensors, prefs) }
            }
        }
    }
}
