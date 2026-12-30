package com.joretro.camera.camera

import androidx.camera.core.CameraEffect
import com.joretro.camera.gl.RetroSurfaceProcessor

/**
 * CameraX [CameraEffect] targeting Preview, VideoCapture, and ImageCapture simultaneously
 * so the active GPU shader (VHS, 35mm Film, or GameBoy) is baked into both the live
 * viewfinder and every recorded MP4 / captured JPEG.
 */
class RetroCameraEffect(
    val processor: RetroSurfaceProcessor
) : CameraEffect(
    PREVIEW or VIDEO_CAPTURE or IMAGE_CAPTURE,
    processor.glExecutor,
    processor,
    { throwable ->
        throwable.printStackTrace()
    }
)
