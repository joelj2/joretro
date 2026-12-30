package com.joretro.camera.filter

enum class RetroFilterMode(
    val id: Int,
    val label: String,
    val badge: String,
    val description: String
) {
    VHS_90S(
        id = 1,
        label = "90s VHS",
        badge = "SP • VHS",
        description = "Scanlines, chroma bleed & camcorder OSD"
    ),
    FILM_35MM(
        id = 2,
        label = "35mm Film",
        badge = "ISO 400",
        description = "Organic silver grain, halation & warm S-curve"
    ),
    GAMEBOY_4COLOR(
        id = 3,
        label = "GameBoy",
        badge = "DMG-01",
        description = "4-color palette with 4x4 Bayer dithering"
    ),
    ORIGINAL(
        id = 0,
        label = "Clean",
        badge = "RAW",
        description = "Unprocessed sensor feed"
    )
}

enum class GameBoyPalette(
    val id: Int,
    val label: String,
    val previewHex: Long
) {
    DMG_OLIVE(0, "DMG Olive", 0xFF8BAC0F),
    POCKET_GRAY(1, "Pocket", 0xFFA5A5A5),
    VIRTUAL_RED(2, "Virtual", 0xFFC81010)
}

enum class AspectRatioMode(
    val label: String
) {
    RATIO_4_3("4:3"),
    RATIO_16_9("16:9")
}

data class RetroFilterConfig(
    val mode: RetroFilterMode = RetroFilterMode.VHS_90S,
    val intensity: Float = 0.85f,
    val vhsTimestampEnabled: Boolean = true,
    val vhsRetroYear: Int? = 1996,
    val gameBoyPalette: GameBoyPalette = GameBoyPalette.DMG_OLIVE,
    val aspectRatioMode: AspectRatioMode = AspectRatioMode.RATIO_4_3
) {
    fun clampedIntensity(): Float = intensity.coerceIn(0f, 1f)
}
