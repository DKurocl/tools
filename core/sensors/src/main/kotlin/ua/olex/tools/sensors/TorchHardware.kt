package ua.olex.tools.sensors

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager

/** A torch with brightness steps; [maxLevel] is 1 when the phone cannot dim it. */
interface TorchHardware {
    val maxLevel: Int
    val defaultLevel: Int
    val isOn: Boolean
    /** Current strength level (1 when off or when the phone cannot dim it). */
    val level: Int
    fun on(level: Int)
    fun off()
    /** Calls [listener] whenever the torch is switched on or off or dimmed, by anyone. Close to stop listening. */
    fun listen(listener: (on: Boolean, level: Int) -> Unit): AutoCloseable
}

/** Switches the torch: off when it is on, otherwise on at the phone's default brightness. */
fun TorchHardware.toggle() { if (isOn) off() else on(defaultLevel) }

/** The back camera's flash through camera2: strength levels from Android 13, on and off before. */
class CameraTorch private constructor(private val manager: CameraManager, private val id: String, override val maxLevel: Int, override val defaultLevel: Int) : TorchHardware {
    private var state = false

    override val isOn: Boolean get() = state
    override val level: Int get() = if (maxLevel > 1 && state) runCatching { manager.getTorchStrengthLevel(id) }.getOrDefault(defaultLevel) else 1

    override fun on(level: Int) {
        if (maxLevel > 1) manager.turnOnTorchWithStrengthLevel(id, level.coerceIn(1, maxLevel)) else manager.setTorchMode(id, true)
    }

    override fun off() = manager.setTorchMode(id, false)

    override fun listen(listener: (Boolean, Int) -> Unit): AutoCloseable {
        val callback = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId == id) { state = enabled; listener(enabled, level) }
            }
            override fun onTorchStrengthLevelChanged(cameraId: String, newStrengthLevel: Int) {
                if (cameraId == id) listener(state, newStrengthLevel)
            }
        }
        manager.registerTorchCallback(callback, null)
        return AutoCloseable { manager.unregisterTorchCallback(callback) }
    }

    companion object {
        /** The back camera that has a flash, or null on a phone without one. */
        fun of(context: Context): CameraTorch? {
            val manager = context.getSystemService(CameraManager::class.java) ?: return null
            val id = manager.cameraIdList.firstOrNull { id ->
                val c = manager.getCameraCharacteristics(id)
                c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true && c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: return null
            val c = manager.getCameraCharacteristics(id)
            val max = c.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
            val default = c.get(CameraCharacteristics.FLASH_INFO_STRENGTH_DEFAULT_LEVEL) ?: 1
            return CameraTorch(manager, id, max.coerceAtLeast(1), default.coerceIn(1, max.coerceAtLeast(1)))
        }
    }
}
