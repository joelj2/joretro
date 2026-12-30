package com.joretro.camera.gl

import android.graphics.SurfaceTexture
import android.opengl.EGLSurface
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import androidx.camera.core.SurfaceOutput
import androidx.camera.core.SurfaceProcessor
import androidx.camera.core.SurfaceRequest
import com.joretro.camera.filter.RetroFilterConfig
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * CameraX [SurfaceProcessor] that intercepts camera frames on an OES [SurfaceTexture],
 * runs the active JoRetro GLSL shader, and renders simultaneously to Preview, VideoCapture,
 * and ImageCapture output surfaces.
 */
class RetroSurfaceProcessor : SurfaceProcessor, SurfaceTexture.OnFrameAvailableListener {

    private val glThread = HandlerThread("JoRetro-GL").apply { start() }
    private val glHandler = Handler(glThread.looper)
    val glExecutor: Executor = Executor { runnable -> glHandler.post(runnable) }

    private val engine = GlShaderEngine()
    private val isReleased = AtomicBoolean(false)

    private var inputSurfaceTexture: SurfaceTexture? = null
    private var inputSurface: Surface? = null

    private val inputMatrix = FloatArray(16)
    private val outputMatrix = FloatArray(16)

    private val outputSurfaces = mutableMapOf<SurfaceOutput, EGLSurface>()

    private val filterConfigRef = AtomicReference(RetroFilterConfig())
    private val isRecordingRef = AtomicBoolean(false)
    private val recordingStartMillisRef = AtomicLong(0L)

    init {
        glHandler.post {
            engine.init()
        }
    }

    fun updateFilterConfig(config: RetroFilterConfig) {
        filterConfigRef.set(config)
    }

    fun setRecordingState(recording: Boolean, startMillis: Long) {
        isRecordingRef.set(recording)
        recordingStartMillisRef.set(startMillis)
    }

    override fun onInputSurface(request: SurfaceRequest) {
        if (isReleased.get()) {
            request.willNotProvideSurface()
            return
        }
        glHandler.post {
            if (isReleased.get()) {
                request.willNotProvideSurface()
                return@post
            }
            val texId = engine.initOrReuseTextureId()
            val surfaceTexture = SurfaceTexture(texId).apply {
                setDefaultBufferSize(request.resolution.width, request.resolution.height)
                setOnFrameAvailableListener(this@RetroSurfaceProcessor, glHandler)
            }
            val surface = Surface(surfaceTexture)
            inputSurfaceTexture = surfaceTexture
            inputSurface = surface

            request.provideSurface(surface, glExecutor) {
                surfaceTexture.setOnFrameAvailableListener(null)
                surfaceTexture.release()
                surface.release()
                if (inputSurfaceTexture === surfaceTexture) {
                    inputSurfaceTexture = null
                    inputSurface = null
                }
            }
        }
    }

    override fun onOutputSurface(surfaceOutput: SurfaceOutput) {
        if (isReleased.get()) {
            surfaceOutput.close()
            return
        }
        glHandler.post {
            if (isReleased.get()) {
                surfaceOutput.close()
                return@post
            }
            val surface = surfaceOutput.getSurface(glExecutor) {
                glHandler.post {
                    outputSurfaces.remove(surfaceOutput)?.let { eglSurface ->
                        engine.destroyWindowSurface(eglSurface)
                    }
                    surfaceOutput.close()
                }
            }
            val eglSurface = engine.createWindowSurface(surface)
            outputSurfaces[surfaceOutput] = eglSurface
        }
    }

    override fun onFrameAvailable(surfaceTexture: SurfaceTexture) {
        if (isReleased.get()) return
        surfaceTexture.updateTexImage()
        surfaceTexture.getTransformMatrix(inputMatrix)

        val config = filterConfigRef.get()
        val isRecording = isRecordingRef.get()
        val elapsedMillis = if (isRecording) {
            (System.currentTimeMillis() - recordingStartMillisRef.get()).coerceAtLeast(0L)
        } else {
            0L
        }

        engine.updateOsdIfNeeded(
            config = config,
            isRecording = isRecording,
            elapsedMillis = elapsedMillis
        )

        val timestampNanos = surfaceTexture.timestamp
        for ((output, eglSurface) in outputSurfaces) {
            output.updateTransformMatrix(outputMatrix, inputMatrix)
            engine.renderToOutput(
                eglSurface = eglSurface,
                width = output.size.width,
                height = output.size.height,
                texMatrix = outputMatrix,
                timestampNanos = timestampNanos,
                config = config
            )
        }
    }

    fun release() {
        if (isReleased.getAndSet(true)) return
        glHandler.post {
            outputSurfaces.keys.toList().forEach { output ->
                outputSurfaces.remove(output)?.let { eglSurface ->
                    engine.destroyWindowSurface(eglSurface)
                }
                output.close()
            }
            inputSurfaceTexture?.release()
            inputSurface?.release()
            engine.release()
            glThread.quitSafely()
        }
    }
}
