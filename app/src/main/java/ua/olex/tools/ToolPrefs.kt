package ua.olex.tools

import android.content.Context
import ua.olex.tools.math.LevelCalibration

/** The few things the tools remember: the level's zero, true north, and the metal detector's feedback. */
class ToolPrefs(context: Context) {
    private val p = context.getSharedPreferences("tools", Context.MODE_PRIVATE)

    var levelCalibration: LevelCalibration
        get() = LevelCalibration(p.getFloat("level_roll", 0f).toDouble(), p.getFloat("level_pitch", 0f).toDouble())
        set(v) { p.edit().putFloat("level_roll", v.rollOffset.toFloat()).putFloat("level_pitch", v.pitchOffset.toFloat()).apply() }

    var trueNorth: Boolean
        get() = p.getBoolean("true_north", false)
        set(v) { p.edit().putBoolean("true_north", v).apply() }

    var metalTone: Boolean
        get() = p.getBoolean("metal_tone", true)
        set(v) { p.edit().putBoolean("metal_tone", v).apply() }

    var metalHaptics: Boolean
        get() = p.getBoolean("metal_haptics", true)
        set(v) { p.edit().putBoolean("metal_haptics", v).apply() }
}
