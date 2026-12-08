package com.morsepro.app.output

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import java.util.concurrent.Executors

/** Commande du flash arrière (mode lampe torche). Les appels sont faits hors du fil UI. */
class TorchController(context: Context) {
    private val manager = context.getSystemService(CameraManager::class.java)
    private val executor = Executors.newSingleThreadExecutor()
    @Volatile private var current = false

    private val cameraId: String? = runCatching {
        manager.cameraIdList.firstOrNull { id ->
            val c = manager.getCameraCharacteristics(id)
            c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        }
    }.getOrNull()

    val available: Boolean get() = cameraId != null

    fun set(on: Boolean) {
        val id = cameraId ?: return
        if (on == current) return
        current = on
        executor.execute { runCatching { manager.setTorchMode(id, on) } }
    }

    fun release() {
        set(false)
        executor.shutdown()
    }
}
