package com.joretro.camera.ui

import android.content.Intent
import android.net.Uri
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joretro.camera.camera.RetroCameraController
import com.joretro.camera.filter.AspectRatioMode
import com.joretro.camera.filter.CamcorderTimestampFormatter
import com.joretro.camera.filter.GameBoyPalette
import com.joretro.camera.filter.RetroFilterMode
import com.joretro.camera.ui.theme.RetroColors
import kotlinx.coroutines.delay

@Composable
fun RetroCameraScreen(
    viewModel: CameraViewModel
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val controller = remember { RetroCameraController(context.applicationContext) }
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FIT_CENTER
        }
    }

    // Push filter updates live to the GL SurfaceProcessor
    LaunchedEffect(uiState.filterConfig) {
        controller.updateFilterConfig(uiState.filterConfig)
    }

    // Push torch updates
    LaunchedEffect(uiState.torchEnabled) {
        controller.setTorch(uiState.torchEnabled)
    }

    // Rebind CameraX whenever lens facing or aspect ratio changes
    LaunchedEffect(uiState.lensFacing, uiState.filterConfig.aspectRatioMode) {
        val hasFlash = controller.bindCamera(
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            lensFacing = uiState.lensFacing,
            aspectRatioMode = uiState.filterConfig.aspectRatioMode,
            torchEnabled = uiState.torchEnabled
        )
        viewModel.setHasFlash(hasFlash)
    }

    // Auto-clear status toast
    LaunchedEffect(uiState.statusBanner) {
        if (uiState.statusBanner != null) {
            delay(2600L)
            viewModel.clearStatusBanner()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            controller.release()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RetroColors.ChassisBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        TopCamcorderBar(
            uiState = uiState,
            onToggleAspectRatio = viewModel::toggleAspectRatio,
            onToggleAudio = viewModel::toggleAudio,
            onToggleTorch = viewModel::toggleTorch,
            onFlipCamera = viewModel::toggleLensFacing
        )

        // Viewfinder area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            val ratio = if (uiState.filterConfig.aspectRatioMode == AspectRatioMode.RATIO_4_3) {
                3f / 4f
            } else {
                9f / 16f
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, RetroColors.DeckBorder, RoundedCornerShape(12.dp))
                    .background(Color.Black)
            ) {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize()
                )

                // Live recording indicator pill (UI-only indicator)
                if (uiState.isRecording) {
                    RecordingPill(
                        elapsedMs = uiState.recordingElapsedMs,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp)
                    )
                }

                // Status toast
                androidx.compose.animation.AnimatedVisibility(
                    visible = uiState.statusBanner != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp)
                ) {
                    Surface(
                        color = RetroColors.ChassisBlack.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, RetroColors.AmberAccent.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = uiState.statusBanner.orEmpty(),
                            color = RetroColors.CreamText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Bottom Hardware Control Deck
        BottomCamcorderDeck(
            uiState = uiState,
            onSelectMode = viewModel::selectMode,
            onIntensityChange = viewModel::setIntensity,
            onToggleOsd = viewModel::toggleVhsTimestamp,
            onCycleVhsYear = viewModel::cycleVhsYear,
            onSelectGbPalette = viewModel::selectGameBoyPalette,
            onCapturePhoto = {
                controller.capturePhoto(
                    onSaved = viewModel::onPhotoSaved,
                    onError = viewModel::onCaptureError
                )
            },
            onToggleRecord = {
                if (uiState.isRecording) {
                    controller.stopRecording()
                } else {
                    controller.startRecording(
                        audioEnabled = uiState.audioEnabled,
                        onStarted = viewModel::onRecordingStarted,
                        onFinalized = viewModel::onRecordingStopped
                    )
                }
            },
            onOpenLastMedia = {
                uiState.lastCapturedUri?.let { uri ->
                    openMediaUri(context, uri, uiState.lastCapturedIsVideo)
                }
            }
        )
    }
}

@Composable
private fun TopCamcorderBar(
    uiState: RetroUiState,
    onToggleAspectRatio: () -> Unit,
    onToggleAudio: () -> Unit,
    onToggleTorch: () -> Unit,
    onFlipCamera: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "JORETRO",
                color = RetroColors.CreamText,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                letterSpacing = 1.5.sp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                color = RetroColors.DeckSurface,
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(1.dp, RetroColors.DeckBorder)
            ) {
                Text(
                    text = uiState.filterConfig.mode.badge,
                    color = RetroColors.AmberAccent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                color = RetroColors.DeckSurface,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, RetroColors.DeckBorder),
                modifier = Modifier
                    .clickable(enabled = !uiState.isRecording, onClick = onToggleAspectRatio)
            ) {
                Text(
                    text = uiState.filterConfig.aspectRatioMode.label,
                    color = RetroColors.CreamText,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }

            IconButton(
                onClick = onToggleAudio,
                enabled = !uiState.isRecording
            ) {
                Icon(
                    imageVector = if (uiState.audioEnabled) Icons.Default.Mic else Icons.Default.MicOff,
                    contentDescription = "Toggle Mic",
                    tint = if (uiState.audioEnabled) RetroColors.CreamText else RetroColors.MutedText
                )
            }

            if (uiState.hasFlash) {
                IconButton(onClick = onToggleTorch) {
                    Icon(
                        imageVector = if (uiState.torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                        contentDescription = "Toggle Torch",
                        tint = if (uiState.torchEnabled) RetroColors.AmberAccent else RetroColors.CreamText
                    )
                }
            }

            IconButton(
                onClick = onFlipCamera,
                enabled = !uiState.isRecording
            ) {
                Icon(
                    imageVector = Icons.Default.Cameraswitch,
                    contentDescription = "Flip Camera",
                    tint = RetroColors.CreamText
                )
            }
        }
    }
}

@Composable
private fun RecordingPill(
    elapsedMs: Long,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "rec_blink")
    val dotAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 500),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rec_alpha"
    )

    Surface(
        modifier = modifier,
        color = Color.Black.copy(alpha = 0.72f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, RetroColors.RecRed.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .alpha(dotAlpha)
                    .clip(CircleShape)
                    .background(RetroColors.RecRed)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "REC ${CamcorderTimestampFormatter.formatElapsedTimer(elapsedMs)}",
                color = RetroColors.CreamText,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun BottomCamcorderDeck(
    uiState: RetroUiState,
    onSelectMode: (RetroFilterMode) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onToggleOsd: () -> Unit,
    onCycleVhsYear: () -> Unit,
    onSelectGbPalette: (GameBoyPalette) -> Unit,
    onCapturePhoto: () -> Unit,
    onToggleRecord: () -> Unit,
    onOpenLastMedia: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(RetroColors.DeckSurface)
            .border(1.dp, RetroColors.DeckBorder)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        // Mode-specific secondary controls (VHS OSD toggle / GameBoy Palette)
        when (uiState.filterConfig.mode) {
            RetroFilterMode.VHS_90S -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ChipButton(
                        label = if (uiState.filterConfig.vhsTimestampEnabled) "OSD: ON" else "OSD: OFF",
                        selected = uiState.filterConfig.vhsTimestampEnabled,
                        onClick = onToggleOsd
                    )
                    ChipButton(
                        label = "YEAR: ${uiState.filterConfig.vhsRetroYear ?: "LIVE"}",
                        selected = uiState.filterConfig.vhsRetroYear != null,
                        onClick = onCycleVhsYear
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
            RetroFilterMode.GAMEBOY_4COLOR -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GameBoyPalette.entries.forEach { palette ->
                        ChipButton(
                            label = palette.label,
                            selected = uiState.filterConfig.gameBoyPalette == palette,
                            accentColor = Color(palette.previewHex),
                            onClick = { onSelectGbPalette(palette) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
            else -> Unit
        }

        // Intensity Slider (hidden in Clean mode)
        if (uiState.filterConfig.mode != RetroFilterMode.ORIGINAL) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "FX",
                    color = RetroColors.MutedText,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    modifier = Modifier.width(26.dp)
                )
                Slider(
                    value = uiState.filterConfig.intensity,
                    onValueChange = onIntensityChange,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = RetroColors.AmberAccent,
                        activeTrackColor = RetroColors.AmberAccent,
                        inactiveTrackColor = RetroColors.DeckBorder
                    )
                )
                Text(
                    text = "${(uiState.filterConfig.intensity * 100).toInt()}%",
                    color = RetroColors.CreamText,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    modifier = Modifier.width(38.dp)
                )
            }
        }

        // Filter mode selector row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            RetroFilterMode.entries.forEach { mode ->
                val selected = uiState.filterConfig.mode == mode
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelectMode(mode) },
                    color = if (selected) RetroColors.AmberAccent else RetroColors.ChassisBlack,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(
                        1.dp,
                        if (selected) RetroColors.AmberAccent else RetroColors.DeckBorder
                    )
                ) {
                    Text(
                        text = mode.label,
                        color = if (selected) Color.Black else RetroColors.CreamText,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 11.sp,
                        maxLines = 1,
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Transport Deck: Gallery | Record Video | Still Photo
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Gallery shortcut
            Surface(
                modifier = Modifier
                    .size(48.dp)
                    .clickable(enabled = uiState.lastCapturedUri != null, onClick = onOpenLastMedia),
                shape = RoundedCornerShape(10.dp),
                color = RetroColors.ChassisBlack,
                border = BorderStroke(1.dp, RetroColors.DeckBorder)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = "Open Last Capture",
                        tint = if (uiState.lastCapturedUri != null) RetroColors.CreamText else RetroColors.DeckBorder
                    )
                }
            }

            // Main Record Video Button
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .border(3.dp, RetroColors.CreamText, CircleShape)
                    .clickable(onClick = onToggleRecord),
                contentAlignment = Alignment.Center
            ) {
                if (uiState.isRecording) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(RetroColors.RecRed),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = "Stop Recording",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(RetroColors.RecRed)
                    )
                }
            }

            // Still Photo Shutter Button
            Surface(
                modifier = Modifier
                    .size(48.dp)
                    .clickable(onClick = onCapturePhoto),
                shape = CircleShape,
                color = RetroColors.ChassisBlack,
                border = BorderStroke(1.5.dp, RetroColors.CreamText)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = "Take Photo",
                        tint = RetroColors.CreamText,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChipButton(
    label: String,
    selected: Boolean,
    accentColor: Color = RetroColors.AmberAccent,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        color = if (selected) accentColor.copy(alpha = 0.2f) else RetroColors.ChassisBlack,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, if (selected) accentColor else RetroColors.DeckBorder)
    ) {
        Text(
            text = label,
            color = if (selected) accentColor else RetroColors.MutedText,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

private fun openMediaUri(context: android.content.Context, uri: Uri, isVideo: Boolean) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, if (isVideo) "video/mp4" else "image/jpeg")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(intent) }
}
