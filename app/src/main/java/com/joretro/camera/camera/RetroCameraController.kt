package com.joretro.camera.camera

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.concurrent.futures.await
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.joretro.camera.filter.AspectRatioMode
import com.joretro.camera.filter.RetroFilterConfig
import com.joretro.camera.gl.RetroSurfaceProcessor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RetroCameraController(
    private val context: Context
) {
    private val surfaceProcessor = RetroSurfaceProcessor()
    private val cameraEffect = RetroCameraEffect(surfaceProcessor)

    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null

    fun updateFilterConfig(config: RetroFilterConfig) {
        surfaceProcessor.updateFilterConfig(config)
    }

    suspend fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lensFacing: Int,
        aspectRatioMode: AspectRatioMode,
        torchEnabled: Boolean
    ): Boolean {
        val provider = cameraProvider ?: ProcessCameraProvider.getInstance(context).await().also {
            cameraProvider = it
        }

        val cameraXAspect = when (aspectRatioMode) {
            AspectRatioMode.RATIO_4_3 -> AspectRatio.RATIO_4_3
            AspectRatioMode.RATIO_16_9 -> AspectRatio.RATIO_16_9
        }
        val resolutionSelector = ResolutionSelector.Builder()
            .setAspectRatioStrategy(
                AspectRatioStrategy(cameraXAspect, AspectRatioStrategy.FALLBACK_RULE_AUTO)
            )
            .build()

        val preview = Preview.Builder()
            .setResolutionSelector(resolutionSelector)
            .build()
            .also { it.surfaceProvider = previewView.surfaceProvider }

        val recorder = Recorder.Builder()
            .setQualitySelector(QualitySelector.from(Quality.FHD))
            .setAspectRatio(cameraXAspect)
            .build()
        val videoCap = VideoCapture.withOutput(recorder)
        videoCapture = videoCap

        val imageCap = ImageCapture.Builder()
            .setResolutionSelector(resolutionSelector)
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
        imageCapture = imageCap

        val selector = CameraSelector.Builder()
            .requireLensFacing(lensFacing)
            .build()

        val useCaseGroup = UseCaseGroup.Builder()
            .addUseCase(preview)
            .addUseCase(videoCap)
            .addUseCase(imageCap)
            .addEffect(cameraEffect)
            .build()

        provider.unbindAll()
        camera = provider.bindToLifecycle(lifecycleOwner, selector, useCaseGroup)

        val hasFlash = camera?.cameraInfo?.hasFlashUnit() == true
        if (hasFlash) {
            camera?.cameraControl?.enableTorch(torchEnabled)
        }
        return hasFlash
    }

    fun setTorch(enabled: Boolean) {
        if (camera?.cameraInfo?.hasFlashUnit() == true) {
            camera?.cameraControl?.enableTorch(enabled)
        }
    }

    fun capturePhoto(
        onSaved: (Uri) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        val capture = imageCapture ?: return
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "JoRetro_$timestamp")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/JoRetro")
            }
        }

        val outputOptions = ImageCapture.OutputFileOptions.Builder(
            context.contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            contentValues
        ).build()

        capture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    outputFileResults.savedUri?.let(onSaved)
                }

                override fun onError(exception: ImageCaptureException) {
                    onError(exception)
                }
            }
        )
    }

    @SuppressLint("MissingPermission")
    fun startRecording(
        audioEnabled: Boolean,
        onStarted: () -> Unit,
        onFinalized: (Uri?, Throwable?) -> Unit
    ) {
        val videoCap = videoCapture ?: return
        if (activeRecording != null) return

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "JoRetro_$timestamp")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/JoRetro")
            }
        }

        val mediaStoreOutput = MediaStoreOutputOptions.Builder(
            context.contentResolver,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        )
            .setContentValues(contentValues)
            .build()

        var pending = videoCap.output.prepareRecording(context, mediaStoreOutput)
        if (audioEnabled) {
            pending = pending.withAudioEnabled()
        }

        activeRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> {
                    surfaceProcessor.setRecordingState(true, System.currentTimeMillis())
                    onStarted()
                }
                is VideoRecordEvent.Finalize -> {
                    surfaceProcessor.setRecordingState(false, 0L)
                    activeRecording = null
                    if (event.hasError()) {
                        onFinalized(null, event.cause ?: IllegalStateException("Recording error ${event.error}"))
                    } else {
                        onFinalized(event.outputResults.outputUri, null)
                    }
                }
            }
        }
    }

    fun stopRecording() {
        activeRecording?.stop()
    }

    fun release() {
        activeRecording?.stop()
        activeRecording = null
        cameraProvider?.unbindAll()
        surfaceProcessor.release()
    }
}
