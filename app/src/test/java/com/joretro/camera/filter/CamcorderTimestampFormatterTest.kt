package com.joretro.camera.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class CamcorderTimestampFormatterTest {

    @Test
    fun `formatElapsedTimer handles zero, seconds, minutes, and hours`() {
        assertEquals("00:00:00", CamcorderTimestampFormatter.formatElapsedTimer(0L))
        assertEquals("00:00:00", CamcorderTimestampFormatter.formatElapsedTimer(-500L))
        assertEquals("00:00:09", CamcorderTimestampFormatter.formatElapsedTimer(9_400L))
        assertEquals("00:01:05", CamcorderTimestampFormatter.formatElapsedTimer(65_000L))
        assertEquals("01:02:03", CamcorderTimestampFormatter.formatElapsedTimer(3_723_000L))
    }

    @Test
    fun `formatOsdDate overrides year when retroYearOverride is set`() {
        val cal = Calendar.getInstance(TimeZone.getDefault()).apply {
            set(2026, Calendar.DECEMBER, 30, 12, 54, 18)
        }
        val formatted = CamcorderTimestampFormatter.formatOsdDate(
            nowMillis = cal.timeInMillis,
            retroYearOverride = 1996
        )
        assertTrue("Expected 1996 in '$formatted'", formatted.endsWith("1996"))
        assertTrue("Expected uppercase DEC in '$formatted'", formatted.startsWith("DEC 30"))
    }

    @Test
    fun `buildVhsOsdContent switches between REC and PLAY`() {
        val now = 1_700_000_000_000L
        val recordingOsd = CamcorderTimestampFormatter.buildVhsOsdContent(
            isRecording = true,
            elapsedMillis = 12_000L,
            nowMillis = now,
            retroYearOverride = 1996
        )
        assertEquals("● REC  00:00:12", recordingOsd.topLeft)
        assertEquals("SP  HQ", recordingOsd.topRight)

        val standbyOsd = CamcorderTimestampFormatter.buildVhsOsdContent(
            isRecording = false,
            elapsedMillis = 0L,
            nowMillis = now,
            retroYearOverride = 1996
        )
        assertEquals("▶ PLAY  00:00:00", standbyOsd.topLeft)
    }
}
