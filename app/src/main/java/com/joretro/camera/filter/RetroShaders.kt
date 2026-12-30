package com.joretro.camera.filter

object RetroShaders {

    const val VERTEX_SHADER = """#version 300 es
layout(location = 0) in vec4 aPosition;
layout(location = 1) in vec4 aTexCoord;

uniform mat4 uTexMatrix;
out vec2 vTexCoord;
out vec2 vScreenUv;

void main() {
    gl_Position = aPosition;
    vTexCoord = (uTexMatrix * aTexCoord).xy;
    vScreenUv = aTexCoord.xy;
}
"""

    const val FRAGMENT_SHADER = """#version 300 es
#extension GL_OES_EGL_image_external_essl3 : require
precision highp float;

in vec2 vTexCoord;
in vec2 vScreenUv;

uniform samplerExternalOES uCameraTexture;
uniform sampler2D uOsdTexture;
uniform vec2 uResolution;
uniform float uTime;
uniform float uIntensity;
uniform int uMode;       // 0=Clean, 1=VHS, 2=35mm, 3=GameBoy
uniform int uOsdEnabled; // 0 or 1
uniform int uGbPalette;  // 0=DMG Olive, 1=Pocket Gray, 2=Virtual Red

out vec4 fragColor;

float hash11(float p) {
    p = fract(p * 0.1031);
    p *= p + 33.33;
    p *= p + p;
    return fract(p);
}

float hash21(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float luma(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

// ------------------------------------------------------------
// 1. 90s VHS CAMCORDER
// ------------------------------------------------------------
vec3 applyVhs90s(vec2 camUv, vec2 screenUv, float intensity) {
    float t = uTime;
    float scanLineIndex = floor(screenUv.y * 240.0);

    // Subtle horizontal tape wobble & per-line tracking jitter
    float wobble = sin(screenUv.y * 12.0 + t * 3.5) * 0.0016 * intensity;
    float lineJitter = (hash11(scanLineIndex + floor(t * 24.0)) - 0.5) * 0.0042 * intensity;

    // Occasional tape glitch band
    float bandPos = fract(t * 0.18);
    float bandDist = abs(screenUv.y - bandPos);
    float glitchBand = smoothstep(0.035, 0.0, bandDist) * step(0.84, hash11(floor(t * 3.0)));
    float glitchOffset = (hash11(scanLineIndex + t * 60.0) - 0.5) * 0.04 * glitchBand * intensity;

    // Head-switching noise near bottom edge
    float headSwitch = smoothstep(0.04, 0.0, screenUv.y);
    float headNoise = (hash11(scanLineIndex * 1.7 + t * 50.0) - 0.5) * 0.06 * headSwitch * intensity;

    vec2 uv = camUv + vec2(wobble + lineJitter + glitchOffset + headNoise, 0.0);

    // Chromatic aberration & analog chroma bleed
    float chromaShift = (0.0032 + 0.003 * glitchBand) * intensity;
    float r = texture(uCameraTexture, clamp(uv + vec2(chromaShift, 0.0), 0.0, 1.0)).r;
    float g = texture(uCameraTexture, clamp(uv, 0.0, 1.0)).g;
    float b = texture(uCameraTexture, clamp(uv - vec2(chromaShift * 1.25, 0.0), 0.0, 1.0)).b;
    vec3 col = vec3(r, g, b);

    // Soften chroma slightly by blending with neighbor horizontal sample
    vec3 colBlur = texture(uCameraTexture, clamp(uv + vec2(0.0045, 0.0), 0.0, 1.0)).rgb;
    float y = luma(col);
    vec3 chroma = mix(col - vec3(y), colBlur - vec3(luma(colBlur)), 0.45 * intensity);
    col = vec3(y) + chroma;

    // Analog tape saturation & lifted black floor
    col = mix(vec3(y), col, 0.92);
    col = col * 0.96 + vec3(0.025, 0.02, 0.035) * intensity;

    // Scanlines
    float scan = sin(screenUv.y * uResolution.y * 1.15);
    col *= 1.0 - (0.14 * intensity * (0.5 + 0.5 * scan));

    // Fine VHS tape snow
    float snow = (hash21(screenUv * uResolution + vec2(t * 173.0, t * 91.0)) - 0.5) * 0.09 * intensity;
    col += vec3(snow);
    col += vec3(0.28) * headSwitch * hash21(vec2(screenUv.x * 300.0, t * 120.0)) * intensity;

    // Subtle CRT edge vignette
    vec2 vigUv = screenUv * 2.0 - 1.0;
    float vig = 1.0 - dot(vigUv, vigUv) * 0.22 * intensity;
    col *= clamp(vig, 0.45, 1.0);

    // Composite baked-in 90s Camcorder OSD
    if (uOsdEnabled == 1) {
        // Flip Y for Android Bitmap -> OpenGL texture coordinates
        vec2 osdUv = vec2(screenUv.x, 1.0 - screenUv.y);
        vec4 osd = texture(uOsdTexture, osdUv);
        // Subtle VHS phosphor bleed on OSD text
        vec4 osdBleed = texture(uOsdTexture, clamp(osdUv + vec2(0.002, 0.0), 0.0, 1.0));
        col = mix(col, osdBleed.rgb * vec3(1.0, 0.65, 0.65), osdBleed.a * 0.25);
        col = mix(col, osd.rgb, osd.a);
    }

    return clamp(col, 0.0, 1.0);
}

// ------------------------------------------------------------
// 2. 35mm FILM GRAIN & HALATION
// ------------------------------------------------------------
vec3 applyFilm35mm(vec2 camUv, vec2 screenUv, float intensity) {
    float t = uTime;

    // Subtle projector gate weave
    vec2 weave = vec2(
        sin(t * 1.9) * 0.0012,
        cos(t * 2.3) * 0.0010
    ) * intensity;
    vec2 uv = clamp(camUv + weave, 0.0, 1.0);

    vec3 col = texture(uCameraTexture, uv).rgb;

    // Warm halation glow around bright highlights
    vec2 texel = 4.5 / max(uResolution, vec2(1.0));
    vec3 h1 = texture(uCameraTexture, clamp(uv + vec2(texel.x, 0.0), 0.0, 1.0)).rgb;
    vec3 h2 = texture(uCameraTexture, clamp(uv - vec2(texel.x, 0.0), 0.0, 1.0)).rgb;
    vec3 h3 = texture(uCameraTexture, clamp(uv + vec2(0.0, texel.y), 0.0, 1.0)).rgb;
    vec3 h4 = texture(uCameraTexture, clamp(uv - vec2(0.0, texel.y), 0.0, 1.0)).rgb;
    vec3 bloom = max((h1 + h2 + h3 + h4) * 0.25 - vec3(0.70), vec3(0.0));
    col += bloom * vec3(1.0, 0.28, 0.08) * 0.75 * intensity;

    // Filmic S-curve & Kodak-inspired warm/cool split tone
    vec3 curved = col * col * (3.0 - 2.0 * col);
    col = mix(col, curved, 0.65 * intensity);
    float y = luma(col);
    vec3 shadowTint = vec3(0.02, 0.04, 0.05);
    vec3 highlightTint = vec3(1.04, 1.00, 0.93);
    col = mix(col + shadowTint * (1.0 - y), col * highlightTint, y * 0.65 * intensity);

    // Lifted matte blacks
    col = mix(col, max(col, vec3(0.035, 0.03, 0.028)), 0.55 * intensity);

    // Organic spatio-temporal silver-halide grain (stronger in midtones)
    vec2 grainCoord = floor(screenUv * uResolution * 0.75);
    float g1 = hash21(grainCoord + vec2(fract(t * 24.0) * 197.0, fract(t * 17.0) * 313.0));
    float g2 = hash21(grainCoord * 0.5 + vec2(fract(t * 12.0) * 89.0, fract(t * 29.0) * 151.0));
    float grain = ((g1 + g2) * 0.5 - 0.5) * 0.19 * intensity;
    float midtoneWeight = 1.0 - abs(y * 2.0 - 1.0) * 0.55;
    col += vec3(grain * midtoneWeight);

    // Optical vignette
    vec2 vigUv = screenUv * 2.0 - 1.0;
    float vig = 1.0 - dot(vigUv, vigUv) * 0.28 * intensity;
    col *= clamp(vig, 0.35, 1.0);

    return clamp(col, 0.0, 1.0);
}

// ------------------------------------------------------------
// 3. GAMEBOY 4-COLOR PIXEL ART (BAYER 4x4 DITHER)
// ------------------------------------------------------------
float bayer4x4(vec2 p) {
    int x = int(mod(p.x, 4.0));
    int y = int(mod(p.y, 4.0));
    int idx = y * 4 + x;
    float m[16] = float[16](
         0.0,  8.0,  2.0, 10.0,
        12.0,  4.0, 14.0,  6.0,
         3.0, 11.0,  1.0,  9.0,
        15.0,  7.0, 13.0,  5.0
    );
    return (m[idx] / 16.0) - 0.5;
}

vec3 gbPaletteColor(int level, int paletteId) {
    if (paletteId == 1) {
        // GameBoy Pocket grayscale
        if (level == 0) return vec3(0.094, 0.094, 0.094);
        if (level == 1) return vec3(0.353, 0.353, 0.353);
        if (level == 2) return vec3(0.647, 0.647, 0.647);
        return vec3(0.910, 0.910, 0.910);
    } else if (paletteId == 2) {
        // Virtual Boy red
        if (level == 0) return vec3(0.078, 0.000, 0.000);
        if (level == 1) return vec3(0.345, 0.000, 0.000);
        if (level == 2) return vec3(0.659, 0.000, 0.000);
        return vec3(0.961, 0.094, 0.094);
    }
    // Classic DMG-01 Olive Green (#0F380F, #306230, #8BAC0F, #9BBC0F)
    if (level == 0) return vec3(0.059, 0.220, 0.059);
    if (level == 1) return vec3(0.188, 0.384, 0.188);
    if (level == 2) return vec3(0.545, 0.675, 0.059);
    return vec3(0.608, 0.737, 0.059);
}

vec3 applyGameBoy(vec2 camUv, vec2 screenUv, float intensity) {
    float aspect = uResolution.y / max(uResolution.x, 1.0);
    vec2 grid = vec2(160.0, max(120.0, floor(160.0 * aspect)));

    // Snap both camera UV and screen UV to pixel grid
    vec2 cell = floor(screenUv * grid);
    vec2 snappedScreen = (cell + 0.5) / grid;

    // Map snapped screen delta back onto transformed camera UV
    vec2 uvStep = (snappedScreen - screenUv);
    // Approximate camera-space sample at cell center
    vec2 sampleUv = clamp(camUv + vec2(uvStep.x, -uvStep.y), 0.0, 1.0);
    vec3 raw = texture(uCameraTexture, sampleUv).rgb;

    // Contrast boost for punchy 4-tone readability
    float y = luma(raw);
    y = clamp((y - 0.5) * (1.0 + 0.35 * intensity) + 0.5, 0.0, 1.0);

    // 4x4 Bayer ordered dithering
    float dither = bayer4x4(cell) * (0.26 * intensity);
    float dithered = clamp(y + dither, 0.0, 0.999);

    int level = int(floor(dithered * 4.0));
    vec3 gbColor = gbPaletteColor(level, uGbPalette);

    // Subtle LCD dot-matrix pixel grid lines
    vec2 inCell = fract(screenUv * grid);
    float gridMask = smoothstep(0.0, 0.08, inCell.x) * smoothstep(0.0, 0.08, inCell.y);
    gbColor *= mix(0.84, 1.0, gridMask);

    return gbColor;
}

void main() {
    float intensity = clamp(uIntensity, 0.0, 1.0);
    vec3 result;

    if (uMode == 1) {
        result = applyVhs90s(vTexCoord, vScreenUv, intensity);
    } else if (uMode == 2) {
        result = applyFilm35mm(vTexCoord, vScreenUv, intensity);
    } else if (uMode == 3) {
        result = applyGameBoy(vTexCoord, vScreenUv, intensity);
    } else {
        result = texture(uCameraTexture, vTexCoord).rgb;
    }

    fragColor = vec4(result, 1.0);
}
"""
}
