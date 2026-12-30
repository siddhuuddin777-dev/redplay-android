package com.redplay.player.ui.player

import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.SubtitleView
import com.redplay.player.core.data.SettingsRepository
import com.redplay.player.core.model.AspectMode
import com.redplay.player.core.model.LongPressSpeedBehavior
import com.redplay.player.core.model.PlayerSettings
import com.redplay.player.core.model.SubtitleAppearance
import com.redplay.player.core.util.ScreenshotHelper
import com.redplay.player.playback.RedPlayEngine
import com.redplay.player.playback.SubtitleHelper
import com.redplay.player.ui.theme.RedPlayColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    engine: RedPlayEngine,
    settingsRepository: SettingsRepository,
    isInPipMode: Boolean,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onCycleRotation: () -> Unit,
    onEnterPip: () -> Unit,
    onSetBrightness: (Float) -> Unit,
    getCurrentBrightness: () -> Float,
    onToggleBackgroundService: (Boolean) -> Unit,
    onSetSystemBarsVisible: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxSystemVol = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }

    val settings by settingsRepository.settingsFlow.collectAsState(initial = PlayerSettings())
    val isPlaying by engine.isPlaying.collectAsState()
    val isBuffering by engine.isBuffering.collectAsState()
    val positionMs by engine.positionMs.collectAsState()
    val bufferedMs by engine.bufferedPositionMs.collectAsState()
    val durationMs by engine.durationMs.collectAsState()
    val title by engine.currentTitle.collectAsState()
    val videoSize by engine.videoSize.collectAsState()
    val currentCues by engine.currentCues.collectAsState()
    val decoderChoice by engine.decoderChoice.collectAsState()
    val decoderBadge by engine.activeDecoderBadge.collectAsState()
    val playbackSpeed by engine.playbackSpeed.collectAsState()
    val repeatMode by engine.repeatMode.collectAsState()
    val abRepeat by engine.abRepeat.collectAsState()
    val backgroundPlay by engine.backgroundPlayEnabled.collectAsState()
    val enhanceEnabled by engine.enhanceEnabled.collectAsState()
    val nightMode by engine.nightModeEnabled.collectAsState()
    val mirrorEnabled by engine.mirrorEnabled.collectAsState()
    val audioTracks by engine.audioTracks.collectAsState()
    val subtitleTracks by engine.subtitleTracks.collectAsState()
    val subtitlesDisabled by engine.subtitlesDisabled.collectAsState()
    val subtitleDelayMs by engine.subtitleDelayMs.collectAsState()
    val sleepMinutes by engine.sleepRemainingMinutes.collectAsState()
    val sleepEndOfVideo by engine.sleepEndOfVideo.collectAsState()
    val statusToast by engine.statusToast.collectAsState()
    val hasPrev by engine.hasPrevious.collectAsState()
    val hasNext by engine.hasNext.collectAsState()
    val streamInfo by engine.streamInfo.collectAsState()

    val eqEnabled by engine.audioEnhancer.eqEnabled.collectAsState()
    val eqPreset by engine.audioEnhancer.selectedPreset.collectAsState()
    val eqBands by engine.audioEnhancer.bandLevelsMb.collectAsState()
    val bassStrength by engine.audioEnhancer.bassStrength.collectAsState()
    val boostAbove100 by engine.audioEnhancer.boostPercent.collectAsState()

    // UI chrome state
    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var showUnlockPill by remember { mutableStateOf(false) }
    var quickExpanded by remember { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf(ActivePlayerSheet.NONE) }
    var showStreamDialog by remember { mutableStateOf(false) }
    var aspectMode by remember { mutableStateOf(AspectMode.FIT) }
    var surfaceViewRef by remember { mutableStateOf<SurfaceView?>(null) }
    var containerWidthPx by remember { mutableFloatStateOf(1f) }
    var containerHeightPx by remember { mutableFloatStateOf(1f) }

    // Pinch-to-zoom & pan state (applied on GPU graphicsLayer for zero 120Hz jank)
    var pinchScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    // Gesture HUD state
    var longPressActive by remember { mutableStateOf(false) }
    var longPressSelectedSpeed by remember { mutableFloatStateOf(2.0f) }
    var preLongPressSpeed by remember { mutableFloatStateOf(1.0f) }

    var showBrightnessHud by remember { mutableStateOf(false) }
    var brightnessPercent by remember { mutableIntStateOf(50) }

    var showVolumeHud by remember { mutableStateOf(false) }
    var volumePercent by remember { mutableIntStateOf(50) }

    var showSeekHud by remember { mutableStateOf(false) }
    var seekDeltaMs by remember { mutableLongStateOf(0L) }
    var seekTargetMs by remember { mutableLongStateOf(0L) }

    var doubleTapSide by remember { mutableIntStateOf(0) }
    var doubleTapAccumSec by remember { mutableIntStateOf(0) }
    var doubleTapResetTick by remember { mutableIntStateOf(0) }

    val externalSubPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            engine.addExternalSubtitle(uri)
        }
    }

    // Sync system bars with controls visibility
    LaunchedEffect(controlsVisible, isInPipMode) {
        onSetSystemBarsVisible(controlsVisible && !isInPipMode)
    }

    // Auto-hide controls after 4 seconds while playing
    LaunchedEffect(controlsVisible, isPlaying, activeSheet, isLocked, longPressActive, quickExpanded) {
        if (controlsVisible && isPlaying && activeSheet == ActivePlayerSheet.NONE && !isLocked && !longPressActive) {
            delay(4_200L)
            controlsVisible = false
        }
    }

    // Auto-hide unlock pill
    LaunchedEffect(showUnlockPill) {
        if (showUnlockPill) {
            delay(2_600L)
            showUnlockPill = false
        }
    }

    // Auto-clear double tap ripple
    LaunchedEffect(doubleTapResetTick) {
        if (doubleTapSide != 0) {
            delay(650L)
            doubleTapSide = 0
            doubleTapAccumSec = 0
        }
    }

    // Compute exact video Surface size based on AspectMode
    val videoAspect = if (videoSize.width > 0 && videoSize.height > 0) {
        (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
    } else {
        16f / 9f
    }
    val containerAspect = containerWidthPx / containerHeightPx.coerceAtLeast(1f)
    val baseScaleX: Float
    val baseScaleY: Float
    when (aspectMode) {
        AspectMode.FIT -> {
            if (videoAspect > containerAspect) {
                baseScaleX = 1f
                baseScaleY = containerAspect / videoAspect
            } else {
                baseScaleX = videoAspect / containerAspect
                baseScaleY = 1f
            }
        }
        AspectMode.FILL -> {
            if (videoAspect > containerAspect) {
                baseScaleX = videoAspect / containerAspect
                baseScaleY = 1f
            } else {
                baseScaleX = 1f
                baseScaleY = containerAspect / videoAspect
            }
        }
        AspectMode.STRETCH -> {
            baseScaleX = 1f
            baseScaleY = 1f
        }
        AspectMode.ORIGINAL -> {
            if (videoSize.width > 0 && videoSize.height > 0 && containerWidthPx > 0f) {
                baseScaleX = (videoSize.width / containerWidthPx).coerceIn(0.25f, 4f)
                baseScaleY = (videoSize.height / containerHeightPx).coerceIn(0.25f, 4f)
            } else {
                baseScaleX = 1f
                baseScaleY = 1f
            }
        }
    }

    val player = remember { engine.getOrCreatePlayer() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged {
                containerWidthPx = it.width.toFloat().coerceAtLeast(1f)
                containerHeightPx = it.height.toFloat().coerceAtLeast(1f)
            },
    ) {
        // Hardware-accelerated SurfaceView (zero copy, HDR/4K/120Hz Snapdragon 7s Gen 4 optimal)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = baseScaleX * pinchScale * if (mirrorEnabled) -1f else 1f
                    scaleY = baseScaleY * pinchScale
                    translationX = panOffset.x
                    translationY = panOffset.y
                },
            contentAlignment = Alignment.Center,
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    SurfaceView(ctx).apply {
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        keepScreenOn = true
                        holder.addCallback(object : SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: SurfaceHolder) {
                                // Match display frame rate gently on API 30+ for judder-free playback
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && videoSize.height > 0) {
                                    runCatching {
                                        holder.surface.setFrameRate(
                                            0f,
                                            android.view.Surface.FRAME_RATE_COMPATIBILITY_DEFAULT,
                                        )
                                    }
                                }
                            }

                            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
                            override fun surfaceDestroyed(holder: SurfaceHolder) = Unit
                        })
                        player.setVideoSurfaceView(this)
                        surfaceViewRef = this
                    }
                },
                update = { sv ->
                    surfaceViewRef = sv
                    // Subtle Clarity Enhance overlay tinting on the View hardware layer
                    if (enhanceEnabled) {
                        val cm = ColorMatrix().apply {
                            setSaturation(1.18f)
                        }
                        val contrast = 1.08f
                        val translate = (-0.5f * contrast + 0.5f) * 255f
                        cm.postConcat(
                            ColorMatrix(
                                floatArrayOf(
                                    contrast, 0f, 0f, 0f, translate,
                                    0f, contrast, 0f, 0f, translate,
                                    0f, 0f, contrast, 0f, translate,
                                    0f, 0f, 0f, 1f, 0f,
                                ),
                            ),
                        )
                        sv.setLayerType(
                            View.LAYER_TYPE_HARDWARE,
                            Paint().apply { colorFilter = ColorMatrixColorFilter(cm) },
                        )
                    } else {
                        sv.setLayerType(View.LAYER_TYPE_NONE, null)
                    }
                },
            )
        }

        DisposableEffect(player) {
            onDispose {
                surfaceViewRef?.let { player.clearVideoSurfaceView(it) }
            }
        }

        // Night mode warm subtle dim overlay (keeps pure AMOLED calm at night)
        if (nightMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x4D1A0E00)),
            )
        }

        // Native Media3 SubtitleView (supports libass ASS/SSA, PGS, VobSub, SRT, VTT, SUB)
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = if (controlsVisible && !isInPipMode) 68.dp else 12.dp),
            factory = { ctx ->
                SubtitleView(ctx).apply {
                    setBackgroundColor(AndroidColor.TRANSPARENT)
                    SubtitleHelper.applyAppearance(this, settings.subtitleAppearance)
                }
            },
            update = { subView ->
                SubtitleHelper.applyAppearance(subView, settings.subtitleAppearance)
                subView.setCues(currentCues.cues)
            },
        )

        // Fullscreen unified MX gesture layer
        if (!isInPipMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(isLocked, settings.longPressBehavior, settings.longPressDefaultSpeed, settings.doubleTapSeekSeconds, settings.maxVolumeBoostPercent) {
                        detectPlayerGestures(
                            isLocked = { isLocked },
                            onLockedTap = { showUnlockPill = !showUnlockPill },
                            onSingleTap = { controlsVisible = !controlsVisible },
                            onDoubleTapSide = { side ->
                                val stepSec = settings.doubleTapSeekSeconds
                                if (doubleTapSide == side) {
                                    doubleTapAccumSec += stepSec
                                } else {
                                    doubleTapSide = side
                                    doubleTapAccumSec = stepSec
                                }
                                doubleTapResetTick++
                                engine.seekBy(side * stepSec * 1000L)
                            },
                            onLongPressSpeedStart = {
                                preLongPressSpeed = engine.playbackSpeed.value
                                val startSpeed = settings.longPressDefaultSpeed
                                longPressSelectedSpeed = startSpeed
                                longPressActive = true
                                engine.setPlaybackSpeed(startSpeed, persist = false)
                                startSpeed
                            },
                            onLongPressSpeedChange = { speed ->
                                longPressSelectedSpeed = speed
                                engine.setPlaybackSpeed(speed, persist = false)
                            },
                            onLongPressSpeedEnd = { finalSpeed ->
                                longPressActive = false
                                if (settings.longPressBehavior == LongPressSpeedBehavior.HOLD_RELEASE) {
                                    engine.setPlaybackSpeed(preLongPressSpeed, persist = false)
                                } else {
                                    engine.setPlaybackSpeed(finalSpeed, persist = true)
                                    engine.showToast("Speed locked at ${finalSpeed}x")
                                }
                            },
                            onHorizontalSeekStart = {
                                showSeekHud = true
                                seekDeltaMs = 0L
                                engine.positionMs.value
                            },
                            onHorizontalSeekDelta = { target, delta ->
                                seekTargetMs = target
                                seekDeltaMs = delta
                            },
                            onHorizontalSeekEnd = { target ->
                                showSeekHud = false
                                engine.seekTo(target, exact = true)
                            },
                            onBrightnessStart = {
                                val current = getCurrentBrightness()
                                brightnessPercent = (current * 100f).toInt().coerceIn(1, 100)
                                showBrightnessHud = true
                                current
                            },
                            onBrightnessChange = { level ->
                                onSetBrightness(level)
                                brightnessPercent = (level * 100f).toInt().coerceIn(1, 100)
                            },
                            onBrightnessEnd = { showBrightnessHud = false },
                            onVolumeStart = {
                                val sysFrac = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxSystemVol
                                val boostFrac = engine.audioEnhancer.boostPercent.value / 100f
                                val combined = (sysFrac + boostFrac).coerceIn(0f, settings.maxVolumeBoostPercent / 100f)
                                volumePercent = (combined * 100f).toInt()
                                showVolumeHud = true
                                combined
                            },
                            onVolumeChange = { frac ->
                                val maxFrac = settings.maxVolumeBoostPercent / 100f
                                val clamped = frac.coerceIn(0f, maxFrac)
                                val sysTarget = (clamped.coerceAtMost(1f) * maxSystemVol).toInt()
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, sysTarget, 0)
                                val extraBoost = ((clamped - 1f).coerceAtLeast(0f) * 100f).toInt()
                                engine.audioEnhancer.setBoostAbove100(extraBoost)
                                volumePercent = (clamped * 100f).toInt()
                            },
                            onVolumeEnd = { showVolumeHud = false },
                            onPinchTransform = { zoom, pan ->
                                val newScale = (pinchScale * zoom).coerceIn(0.6f, 4.0f)
                                pinchScale = newScale
                                if (newScale <= 1.02f) {
                                    panOffset = Offset.Zero
                                } else {
                                    val maxX = containerWidthPx * (newScale - 1f) * 0.5f
                                    val maxY = containerHeightPx * (newScale - 1f) * 0.5f
                                    panOffset = Offset(
                                        x = (panOffset.x + pan.x).coerceIn(-maxX, maxX),
                                        y = (panOffset.y + pan.y).coerceIn(-maxY, maxY),
                                    )
                                }
                            },
                            getDurationMs = { engine.durationMs.value },
                            getMaxVolumeFrac = { settings.maxVolumeBoostPercent / 100f },
                            haptic = haptic,
                        )
                    },
            )
        }

        // Buffering spinner (crisp Red #FF2A3C)
        if (isBuffering && !isInPipMode) {
            CircularProgressIndicator(
                color = RedPlayColors.AccentRed,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(40.dp),
            )
        }

        // Double-tap seek ripples (-10s / +10s)
        if (!isInPipMode) {
            DoubleTapRippleOverlay(side = doubleTapSide, accumulatedSeconds = doubleTapAccumSec)
        }

        // MX Player Chrome Overlay (hidden when locked or in PiP)
        if (!isInPipMode && !isLocked) {
            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(tween(140)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Column(modifier = Modifier.fillMaxWidth().displayCutoutPadding()) {
                    PlayerTopBar(
                        title = title,
                        showEnhanceButton = settings.showEnhanceButton,
                        enhanceEnabled = enhanceEnabled,
                        hasActiveSubtitles = !subtitlesDisabled && subtitleTracks.any { it.isSelected },
                        decoderBadge = decoderBadge,
                        onBack = onBack,
                        onToggleEnhance = { engine.toggleEnhance() },
                        onOpenAudio = { activeSheet = ActivePlayerSheet.AUDIO },
                        onOpenSubtitles = { activeSheet = ActivePlayerSheet.SUBTITLES },
                        onCycleDecoder = { engine.cycleDecoder() },
                        onOpenOverflow = { activeSheet = ActivePlayerSheet.OVERFLOW },
                    )

                    PlayerQuickActions(
                        playbackSpeed = playbackSpeed,
                        eqActive = eqEnabled || boostAbove100 > 0,
                        backgroundPlayEnabled = backgroundPlay,
                        expanded = quickExpanded,
                        nightModeEnabled = nightMode,
                        repeatMode = repeatMode,
                        abRepeat = abRepeat,
                        mirrorEnabled = mirrorEnabled,
                        sleepActive = sleepMinutes != null || sleepEndOfVideo,
                        onOpenEqualizer = { activeSheet = ActivePlayerSheet.EQUALIZER },
                        onOpenSpeed = { activeSheet = ActivePlayerSheet.SPEED },
                        onTakeScreenshot = {
                            val sv = surfaceViewRef
                            if (sv != null) {
                                scope.launch {
                                    ScreenshotHelper.captureAndSave(context, sv, title)
                                        .onSuccess { path -> engine.showToast("Saved: $path") }
                                        .onFailure { err -> engine.showToast("Screenshot failed: ${err.message}") }
                                }
                            } else {
                                engine.showToast("Video surface not ready")
                            }
                        },
                        onToggleBackgroundPlay = {
                            val enabled = engine.toggleBackgroundPlay()
                            onToggleBackgroundService(enabled)
                        },
                        onCycleRotation = onCycleRotation,
                        onToggleExpand = { quickExpanded = !quickExpanded },
                        onToggleNightMode = { engine.toggleNightMode() },
                        onCycleRepeat = { engine.cycleRepeatMode() },
                        onCycleAbRepeat = { engine.cycleAbRepeat() },
                        onToggleMirror = { engine.toggleMirror() },
                        onOpenSleepTimer = { activeSheet = ActivePlayerSheet.SLEEP_TIMER },
                    )
                }
            }

            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(tween(140)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                PlayerBottomBar(
                    positionMs = positionMs,
                    bufferedPositionMs = bufferedMs,
                    durationMs = durationMs,
                    isPlaying = isPlaying,
                    hasPrevious = hasPrev,
                    hasNext = hasNext,
                    onSeek = { pos, exact -> engine.seekTo(pos, exact) },
                    onLock = {
                        isLocked = true
                        controlsVisible = false
                        showUnlockPill = true
                    },
                    onPrevious = { engine.skipPrevious() },
                    onPlayPause = { engine.togglePlayPause() },
                    onNext = { engine.skipNext() },
                    onCycleAspect = {
                        pinchScale = 1f
                        panOffset = Offset.Zero
                        aspectMode = aspectMode.next()
                        engine.showToast(aspectMode.label)
                    },
                    onEnterPip = onEnterPip,
                    modifier = Modifier.displayCutoutPadding(),
                )
            }
        }

        // Lock pill when locked
        if (isLocked && !isInPipMode) {
            LockUnlockPill(
                visible = showUnlockPill,
                onUnlock = {
                    isLocked = false
                    showUnlockPill = false
                    controlsVisible = true
                },
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .displayCutoutPadding()
                    .padding(start = 24.dp),
            )
        }

        // Floating HUD Indicators
        if (!isInPipMode) {
            LongPressSpeedHud(
                visible = longPressActive,
                selectedSpeed = longPressSelectedSpeed,
                behavior = settings.longPressBehavior,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 20.dp),
            )

            VerticalLevelHud(
                visible = showBrightnessHud,
                isVolume = false,
                percent = brightnessPercent,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 64.dp),
            )

            VerticalLevelHud(
                visible = showVolumeHud,
                isVolume = true,
                percent = volumePercent,
                maxPercent = settings.maxVolumeBoostPercent,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 64.dp),
            )

            SeekPreviewHud(
                visible = showSeekHud,
                deltaMs = seekDeltaMs,
                targetPositionMs = seekTargetMs,
                modifier = Modifier.align(Alignment.Center),
            )

            StatusToastPill(
                message = statusToast,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (controlsVisible) 104.dp else 36.dp),
            )
        }

        // Frosted Sheets
        when (activeSheet) {
            ActivePlayerSheet.AUDIO -> AudioTracksSheet(
                tracks = audioTracks,
                onSelect = { engine.selectAudioTrack(it) },
                onDismiss = { activeSheet = ActivePlayerSheet.NONE },
            )

            ActivePlayerSheet.SUBTITLES -> SubtitlesSheet(
                tracks = subtitleTracks,
                subtitlesDisabled = subtitlesDisabled,
                delayMs = subtitleDelayMs,
                appearance = settings.subtitleAppearance,
                onSelectTrack = { engine.selectSubtitleTrack(it) },
                onLoadExternal = {
                    externalSubPicker.launch(arrayOf("*/*"))
                },
                onAdjustDelay = { engine.adjustSubtitleDelay(it) },
                onResetDelay = { engine.setSubtitleDelay(0L) },
                onAppearanceChange = { updated: SubtitleAppearance ->
                    scope.launch {
                        settingsRepository.update { it.copy(subtitleAppearance = updated) }
                    }
                },
                onDismiss = { activeSheet = ActivePlayerSheet.NONE },
            )

            ActivePlayerSheet.EQUALIZER -> EqualizerSheet(
                eqEnabled = eqEnabled,
                selectedPreset = eqPreset,
                bandLabels = engine.audioEnhancer.bandLabels,
                bandLevelsMb = eqBands,
                minBandMb = engine.audioEnhancer.minBandMb,
                maxBandMb = engine.audioEnhancer.maxBandMb,
                bassStrength = bassStrength,
                boostAbove100 = boostAbove100,
                maxBoostExtraPercent = (settings.maxVolumeBoostPercent - 100).coerceAtLeast(0),
                onToggleEq = { engine.audioEnhancer.setEqEnabled(it) },
                onSelectPreset = { engine.audioEnhancer.selectPreset(it) },
                onBandChange = { idx, level -> engine.audioEnhancer.setBandLevel(idx, level) },
                onBassChange = { engine.audioEnhancer.setBassStrength(it) },
                onBoostChange = { engine.audioEnhancer.setBoostAbove100(it) },
                onDismiss = { activeSheet = ActivePlayerSheet.NONE },
            )

            ActivePlayerSheet.SPEED -> SpeedSheet(
                currentSpeed = playbackSpeed,
                onSelectSpeed = { engine.setPlaybackSpeed(it, persist = true) },
                onDismiss = { activeSheet = ActivePlayerSheet.NONE },
            )

            ActivePlayerSheet.DECODER -> DecoderSheet(
                currentChoice = decoderChoice,
                onSelect = { engine.applyDecoderChoice(it, persist = true) },
                onDismiss = { activeSheet = ActivePlayerSheet.NONE },
            )

            ActivePlayerSheet.SLEEP_TIMER -> SleepTimerSheet(
                remainingMinutes = sleepMinutes,
                endOfVideo = sleepEndOfVideo,
                onSetMinutes = { engine.setSleepTimerMinutes(it) },
                onSetEndOfVideo = { engine.setSleepEndOfVideo() },
                onDismiss = { activeSheet = ActivePlayerSheet.NONE },
            )

            ActivePlayerSheet.INFO -> StreamInfoSheet(
                info = streamInfo,
                onDismiss = { activeSheet = ActivePlayerSheet.NONE },
            )

            ActivePlayerSheet.OVERFLOW -> OverflowMenuSheet(
                onOpenSubtitles = { activeSheet = ActivePlayerSheet.SUBTITLES },
                onOpenDecoder = { activeSheet = ActivePlayerSheet.DECODER },
                onOpenEqualizer = { activeSheet = ActivePlayerSheet.EQUALIZER },
                onOpenSleepTimer = { activeSheet = ActivePlayerSheet.SLEEP_TIMER },
                onOpenInfo = { activeSheet = ActivePlayerSheet.INFO },
                onOpenNetworkStream = { showStreamDialog = true },
                onOpenSettings = onOpenSettings,
                onDismiss = { activeSheet = ActivePlayerSheet.NONE },
            )

            ActivePlayerSheet.NONE -> Unit
        }

        if (showStreamDialog) {
            var urlInput by remember { mutableStateOf("") }
            FrostedSheetDialog(title = "Open Network Stream", onDismiss = { showStreamDialog = false }) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    placeholder = { Text("https://... (.mp4, .mkv, .m3u8)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RedPlayColors.AccentRed,
                        unfocusedBorderColor = RedPlayColors.MatteDivider,
                        cursorColor = RedPlayColors.AccentRed,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showStreamDialog = false }) {
                        Text("Cancel", color = RedPlayColors.TextSecondary)
                    }
                    Button(
                        onClick = {
                            val trimmed = urlInput.trim()
                            if (trimmed.isNotEmpty()) {
                                val parsed = Uri.parse(trimmed)
                                engine.openExternalUri(parsed, parsed.lastPathSegment ?: trimmed)
                                showStreamDialog = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RedPlayColors.AccentRed),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text("Play", color = Color.White)
                    }
                }
            }
        }
    }
}
