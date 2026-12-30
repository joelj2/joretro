package com.joretro.camera.filter

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class VhsOsdContent(
    val topLeft: String,
    val topRight: String,
    val bottomLeft: String,
    val bottomRight: String
)

object CamcorderTimestampFormatter {

    fun formatElapsedTimer(elapsedMillis: Long): String {
        val totalSeconds = (elapsedMillis.coerceAtLeast(0L) / 1000L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }

    fun formatOsdDate(nowMillis: Long, retroYearOverride: Int? = 1996): String {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            if (retroYearOverride != null) {
                set(Calendar.YEAR, retroYearOverride)
            }
        }
        val formatter = SimpleDateFormat("MMM dd yyyy", Locale.US)
        return formatter.format(Date(calendar.timeInMillis)).uppercase(Locale.US)
    }

    fun formatOsdTime(nowMillis: Long): String {
        val formatter = SimpleDateFormat("hh:mm:ss a", Locale.US)
        return formatter.format(Date(nowMillis)).uppercase(Locale.US)
    }

    fun buildVhsOsdContent(
        isRecording: Boolean,
        elapsedMillis: Long,
        nowMillis: Long,
        retroYearOverride: Int? = 1996
    ): VhsOsdContent {
        val transport = if (isRecording) "● REC" else "▶ PLAY"
        val timer = formatElapsedTimer(elapsedMillis)
        val time = formatOsdTime(nowMillis)
        val date = formatOsdDate(nowMillis, retroYearOverride)
        return VhsOsdContent(
            topLeft = "$transport  $timer",
            topRight = "SP  HQ",
            bottomLeft = time,
            bottomRight = date
        )
    }
}
