package com.joretro.camera.filter

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Typeface

/**
 * Renders the authentic 90s camcorder OSD (REC/PLAY, SP, elapsed timer, and retro date/time)
 * onto a transparent ARGB_8888 Bitmap so it can be uploaded to an OpenGL texture and baked
 * directly into live preview and recorded MP4 frames.
 */
class OsdOverlayRenderer(
    private val width: Int = 720,
    private val height: Int = 960
) {
    val bitmap: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bitmap)

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.MONOSPACE
        textSize = 30f
        color = Color.WHITE
        setShadowLayer(3f, 2f, 2f, Color.argb(210, 0, 0, 0))
    }

    private val recDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 52, 42)
        style = Paint.Style.FILL
    }

    private var lastSignature: String = ""

    /**
     * Updates the bitmap only when the displayed text or blink phase changes.
     * Returns true if the bitmap was redrawn and needs re-uploading to GL.
     */
    fun updateIfNeeded(
        isRecording: Boolean,
        elapsedMillis: Long,
        nowMillis: Long,
        retroYearOverride: Int?
    ): Boolean {
        val blinkOn = (nowMillis / 500L) % 2L == 0L
        val osd = CamcorderTimestampFormatter.buildVhsOsdContent(
            isRecording = isRecording,
            elapsedMillis = elapsedMillis,
            nowMillis = nowMillis,
            retroYearOverride = retroYearOverride
        )
        val signature = "${osd.topLeft}|${osd.bottomLeft}|${osd.bottomRight}|$isRecording|$blinkOn"
        if (signature == lastSignature) return false
        lastSignature = signature

        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

        val padX = width * 0.055f
        val topY = height * 0.075f
        val bottomY1 = height * 0.90f
        val bottomY2 = height * 0.945f

        // Top-left: ● REC  00:00:12 (or ▶ PLAY  00:00:00)
        if (isRecording) {
            if (blinkOn) {
                canvas.drawCircle(padX + 10f, topY - 10f, 10f, recDotPaint)
            }
            textPaint.color = Color.WHITE
            canvas.drawText("REC  ${CamcorderTimestampFormatter.formatElapsedTimer(elapsedMillis)}", padX + 30f, topY, textPaint)
        } else {
            textPaint.color = Color.WHITE
            canvas.drawText(osd.topLeft, padX, topY, textPaint)
        }

        // Top-right: SP  HQ
        textPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(osd.topRight, width - padX, topY, textPaint)

        // Bottom-right: Time + Date (classic 90s Handycam layout)
        textPaint.color = Color.rgb(245, 242, 232)
        canvas.drawText(osd.bottomLeft, width - padX, bottomY1, textPaint)
        canvas.drawText(osd.bottomRight, width - padX, bottomY2, textPaint)
        textPaint.textAlign = Paint.Align.LEFT

        return true
    }
}
