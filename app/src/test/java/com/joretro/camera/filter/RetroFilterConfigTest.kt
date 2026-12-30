package com.joretro.camera.filter

import org.junit.Assert.assertEquals
import org.junit.Test

class RetroFilterConfigTest {

    @Test
    fun `clampedIntensity clamps out of range values`() {
        assertEquals(0f, RetroFilterConfig(intensity = -0.5f).clampedIntensity(), 0.0001f)
        assertEquals(1f, RetroFilterConfig(intensity = 1.8f).clampedIntensity(), 0.0001f)
        assertEquals(0.65f, RetroFilterConfig(intensity = 0.65f).clampedIntensity(), 0.0001f)
    }

    @Test
    fun `filter mode ids match shader uniform constants`() {
        assertEquals(0, RetroFilterMode.ORIGINAL.id)
        assertEquals(1, RetroFilterMode.VHS_90S.id)
        assertEquals(2, RetroFilterMode.FILM_35MM.id)
        assertEquals(3, RetroFilterMode.GAMEBOY_4COLOR.id)
    }
}
