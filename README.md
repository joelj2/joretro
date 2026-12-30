# JoRetro — Live 90s VHS, Film & Pixel-Art Camera

Real-time Android camera app built with **CameraX**, **OpenGL ES 3.0 (GLSL)**, and **Jetpack Compose** that applies authentic retro GPU shaders live to both the viewfinder and recorded MP4 video / captured photos.

## Filter Modes

1. **90s VHS (`VHS_90S`)**
   - Horizontal tape wobble, per-line tracking jitter, and occasional glitch bands
   - Bottom-edge head-switching noise & tape snow
   - Analog chroma bleed & RGB channel separation + CRT scanlines
   - **Baked-in 90s Camcorder OSD**: `● REC` / `▶ PLAY`, elapsed timer, `SP HQ`, and toggleable retro year (`1996` / `1999` / `LIVE`) composited directly into the GL pipeline so it appears in saved `.mp4` videos

2. **35mm Film (`FILM_35MM`)**
   - Spatio-temporal silver-halide grain weighted toward midtones
   - Warm red-orange halation around bright highlights
   - Filmic S-curve + warm highlight / cool shadow split-tone + subtle gate weave & vignette

3. **GameBoy 4-Color (`GAMEBOY_4COLOR`)**
   - Real-time downsampling to a 160px-wide pixel grid
   - 4×4 Bayer ordered dithering
   - Selectable 4-shade palettes: **DMG Olive**, **Pocket Gray**, and **Virtual Red**, with subtle LCD dot-matrix grid lines

4. **Clean (`ORIGINAL`)**
   - Unprocessed sensor feed for quick comparison

## Architecture

- [`RetroSurfaceProcessor.kt`](app/src/main/java/com/joretro/camera/gl/RetroSurfaceProcessor.kt): Implements CameraX `SurfaceProcessor` on a dedicated `JoRetro-GL` `HandlerThread`, rendering each OES camera frame into `Preview`, `VideoCapture`, and `ImageCapture` output surfaces with `eglPresentationTimeANDROID` timestamps.
- [`GlShaderEngine.kt`](app/src/main/java/com/joretro/camera/gl/GlShaderEngine.kt) & [`RetroShaders.kt`](app/src/main/java/com/joretro/camera/filter/RetroShaders.kt): EGL14 + OpenGL ES 3.0 shader pipeline.
- [`RetroCameraController.kt`](app/src/main/java/com/joretro/camera/camera/RetroCameraController.kt): Binds CameraX `UseCaseGroup` with `RetroCameraEffect`, saving MP4 videos to `Movies/JoRetro` and JPEGs to `Pictures/JoRetro`.
- [`RetroCameraScreen.kt`](app/src/main/java/com/joretro/camera/ui/RetroCameraScreen.kt): Tactile dark camcorder Jetpack Compose UI.

## Building

Open the project root in **Android Studio** (Ladybug or newer, JDK 17, Android SDK 35) and run on a physical Android device (API 26+) to test live CameraX + OpenGL ES 3.0 shader recording.
# joretro
