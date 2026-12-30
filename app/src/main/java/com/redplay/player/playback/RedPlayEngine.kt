package com.redplay.player.playback

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.redplay.player.core.data.SettingsRepository
import com.redplay.player.core.data.VideoStateStore
import com.redplay.player.core.model.AbRepeatState
import com.redplay.player.core.model.DecoderChoice
import com.redplay.player.core.model.PlayerSettings
import com.redplay.player.core.model.RepeatModeChoice
import com.redplay.player.core.model.SelectableTrack
import com.redplay.player.core.model.StreamInfo
import com.redplay.player.core.model.VideoItem
import com.redplay.player.core.util.Formatters
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.DecoderManager
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.DecoderMode
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegMediaSourceFactory
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import io.github.anilbeesetti.nextlib.media3ext.renderer.subtitleDelayMilliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Core universal playback engine powered by Media3 ExoPlayer + NextLib FFmpeg extension.
 *
 * Features:
 * - HW+ (hardware MediaCodec preferred, automatic FFmpeg fallback), HW (system MediaCodec), SW (pure FFmpeg).
 * - Automatic runtime fallback to FFmpeg SW decoder AND FFmpeg container extractor on errors (zero fail).
 * - Full embedded + external SRT/ASS/SSA/VTT/SUB/PGS/VobSub/DVB support via libass + Media3.
 * - Multi-audio track switching with per-video persistence.
 * - LoudnessEnhancer (200% boost), 5-band Equalizer, BassBoost.
 * - Gapless playlist support, A–B repeat, loop modes, sleep timer, and resume position memory.
 */
@OptIn(UnstableApi::class)
class RedPlayEngine(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val stateStore: VideoStateStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    val audioEnhancer = AudioEnhancerController()

    private var decoderManager: DecoderManager? = null
    private var trackSelector: DefaultTrackSelector? = null
    private var exoPlayer: ExoPlayer? = null
    private var dataSourceFactory: DefaultDataSource.Factory? = null

    private var triedSwFallbackForItem = false
    private var triedFfmpegExtractorForItem = false
    private var isOpeningPlaylist = false
    private var pendingResumeUri: String? = null
    private var pendingResumePosMs = 0L
    private var resumeVerifiedForCurrentItem = false
    private var hasReadyPosition = false
    private var pendingAudioRestoreUri: String? = null
    private var currentQueue: List<VideoItem> = emptyList()
    private var currentExternalSubs: Map<String, List<MediaItem.SubtitleConfiguration>> = emptyMap()
    private var progressJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var toastClearJob: Job? = null
    private var currentSettings: PlayerSettings = PlayerSettings()

    // Observed UI states
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isBuffering = MutableStateFlow(false)
    val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _bufferedPositionMs = MutableStateFlow(0L)
    val bufferedPositionMs: StateFlow<Long> = _bufferedPositionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _currentTitle = MutableStateFlow("")
    val currentTitle: StateFlow<String> = _currentTitle.asStateFlow()

    private val _currentUri = MutableStateFlow("")
    val currentUri: StateFlow<String> = _currentUri.asStateFlow()

    private val _videoSize = MutableStateFlow(VideoSize.UNKNOWN)
    val videoSize: StateFlow<VideoSize> = _videoSize.asStateFlow()

    private val _currentCues = MutableStateFlow(CueGroup.EMPTY_TIME_ZERO)
    val currentCues: StateFlow<CueGroup> = _currentCues.asStateFlow()

    private val _decoderChoice = MutableStateFlow(DecoderChoice.HW_PLUS)
    val decoderChoice: StateFlow<DecoderChoice> = _decoderChoice.asStateFlow()

    private val _activeDecoderBadge = MutableStateFlow("HW+")
    val activeDecoderBadge: StateFlow<String> = _activeDecoderBadge.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _repeatMode = MutableStateFlow(RepeatModeChoice.OFF)
    val repeatMode: StateFlow<RepeatModeChoice> = _repeatMode.asStateFlow()

    private val _abRepeat = MutableStateFlow(AbRepeatState())
    val abRepeat: StateFlow<AbRepeatState> = _abRepeat.asStateFlow()

    private val _backgroundPlayEnabled = MutableStateFlow(false)
    val backgroundPlayEnabled: StateFlow<Boolean> = _backgroundPlayEnabled.asStateFlow()

    private val _enhanceEnabled = MutableStateFlow(false)
    val enhanceEnabled: StateFlow<Boolean> = _enhanceEnabled.asStateFlow()

    private val _nightModeEnabled = MutableStateFlow(false)
    val nightModeEnabled: StateFlow<Boolean> = _nightModeEnabled.asStateFlow()

    private val _mirrorEnabled = MutableStateFlow(false)
    val mirrorEnabled: StateFlow<Boolean> = _mirrorEnabled.asStateFlow()

    private val _audioTracks = MutableStateFlow<List<SelectableTrack>>(emptyList())
    val audioTracks: StateFlow<List<SelectableTrack>> = _audioTracks.asStateFlow()

    private val _subtitleTracks = MutableStateFlow<List<SelectableTrack>>(emptyList())
    val subtitleTracks: StateFlow<List<SelectableTrack>> = _subtitleTracks.asStateFlow()

    private val _subtitlesDisabled = MutableStateFlow(false)
    val subtitlesDisabled: StateFlow<Boolean> = _subtitlesDisabled.asStateFlow()

    private val _subtitleDelayMs = MutableStateFlow(0L)
    val subtitleDelayMs: StateFlow<Long> = _subtitleDelayMs.asStateFlow()

    private val _sleepRemainingMinutes = MutableStateFlow<Int?>(null)
    val sleepRemainingMinutes: StateFlow<Int?> = _sleepRemainingMinutes.asStateFlow()

    private val _sleepEndOfVideo = MutableStateFlow(false)
    val sleepEndOfVideo: StateFlow<Boolean> = _sleepEndOfVideo.asStateFlow()

    private val _statusToast = MutableStateFlow<String?>(null)
    val statusToast: StateFlow<String?> = _statusToast.asStateFlow()

    private val _hasPrevious = MutableStateFlow(false)
    val hasPrevious: StateFlow<Boolean> = _hasPrevious.asStateFlow()

    private val _hasNext = MutableStateFlow(false)
    val hasNext: StateFlow<Boolean> = _hasNext.asStateFlow()

    private val _streamInfo = MutableStateFlow<StreamInfo?>(null)
    val streamInfo: StateFlow<StreamInfo?> = _streamInfo.asStateFlow()

    init {
        scope.launch {
            settingsRepository.settingsFlow.collect { currentSettings = it }
        }
    }

    fun getOrCreatePlayer(): ExoPlayer {
        exoPlayer?.let { return it }

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("RedPlay/1.0 (Android; Media3+FFmpeg)")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
        val dsFactory = DefaultDataSource.Factory(context, httpFactory)
        dataSourceFactory = dsFactory

        val selector = DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setTunnelingEnabled(false)
                .setAllowVideoMixedMimeTypeAdaptiveness(true)
                .setAllowAudioMixedMimeTypeAdaptiveness(true)
                .build()
        }
        trackSelector = selector

        val manager = DecoderManager(
            initialVideoMode = mapDecoderMode(_decoderChoice.value),
            initialAudioMode = mapDecoderMode(_decoderChoice.value),
        )
        decoderManager = manager

        val renderersFactory = NextRenderersFactory(context).setDecoderManager(manager)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 20_000,
                /* maxBufferMs = */ 60_000,
                /* bufferForPlaybackMs = */ 500,
                /* bufferForPlaybackAfterRebufferMs = */ 1_500,
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val player = ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(selector)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dsFactory))
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekParameters(SeekParameters.CLOSEST_SYNC)
            .build()

        manager.attach(player)
        audioEnhancer.attachAudioSession(player.audioSessionId)
        player.addListener(playerListener)
        exoPlayer = player
        startProgressTicker()
        return player
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _isPlaying.value = isPlaying
            if (!isPlaying && !isOpeningPlaylist && hasReadyPosition) {
                persistCurrentState()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _isBuffering.value = playbackState == Player.STATE_BUFFERING
            val player = exoPlayer ?: return
            if (playbackState == Player.STATE_READY) {
                val dur = player.duration.coerceAtLeast(0L)
                if (dur > 0L) _durationMs.value = dur

                // Guarantee initial resume seek lands at saved position even if MKV/codec resets to 0
                if (!resumeVerifiedForCurrentItem &&
                    pendingResumeUri == _currentUri.value &&
                    pendingResumePosMs > 2_000L
                ) {
                    val actualPos = player.currentPosition.coerceAtLeast(0L)
                    val safeTarget = if (dur > 0L) {
                        pendingResumePosMs.coerceIn(0L, (dur - 1_000L).coerceAtLeast(0L))
                    } else {
                        pendingResumePosMs
                    }
                    if (kotlin.math.abs(actualPos - safeTarget) > 2_500L && actualPos < 2_000L) {
                        resumeVerifiedForCurrentItem = true
                        player.setSeekParameters(SeekParameters.CLOSEST_SYNC)
                        player.seekTo(safeTarget)
                        _positionMs.value = safeTarget
                    } else {
                        resumeVerifiedForCurrentItem = true
                        _positionMs.value = actualPos
                    }
                } else {
                    resumeVerifiedForCurrentItem = true
                }

                hasReadyPosition = true
                isOpeningPlaylist = false
                updateActiveDecoderBadge()
                refreshStreamInfo()
                maybeRestorePendingAudioTrack()
            } else if (playbackState == Player.STATE_ENDED && _sleepEndOfVideo.value) {
                _sleepEndOfVideo.value = false
                player.pause()
                showToast("Sleep timer paused playback")
            }
        }

        override fun onRenderedFirstFrame() {
            val player = exoPlayer ?: return
            if (hasReadyPosition && resumeVerifiedForCurrentItem) {
                val pos = player.currentPosition.coerceAtLeast(0L)
                if (pos > 0L || pendingResumePosMs <= 2_000L) {
                    _positionMs.value = pos
                }
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            _videoSize.value = videoSize
            refreshStreamInfo()
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            audioEnhancer.attachAudioSession(audioSessionId)
        }

        override fun onCues(cueGroup: CueGroup) {
            _currentCues.value = cueGroup
        }

        override fun onTracksChanged(tracks: Tracks) {
            parseTracks(tracks)
            updateActiveDecoderBadge()
            refreshStreamInfo()
            maybeRestorePendingAudioTrack()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val player = exoPlayer ?: return
            val uriStr = mediaItem?.localConfiguration?.uri?.toString().orEmpty()
            val isSameInitialItem = isOpeningPlaylist && uriStr == pendingResumeUri

            if (!isSameInitialItem) {
                triedSwFallbackForItem = false
                triedFfmpegExtractorForItem = false
                _abRepeat.value = AbRepeatState()
                pendingResumeUri = uriStr
                pendingResumePosMs = 0L
                resumeVerifiedForCurrentItem = true
                hasReadyPosition = false
            }

            val title = mediaItem?.mediaMetadata?.title?.toString()
                ?.takeIf { it.isNotBlank() }
                ?: uriStr.substringAfterLast('/').substringBefore('?').ifEmpty { "Video" }
            _currentUri.value = uriStr
            _currentTitle.value = title
            _hasPrevious.value = player.hasPreviousMediaItem()
            _hasNext.value = player.hasNextMediaItem()
            pendingAudioRestoreUri = uriStr
            if (uriStr.isNotEmpty() && !com.redplay.player.core.util.VaultAuthGate.isPrivateVaultUri(uriStr)) {
                scope.launch { stateStore.setLastPlayedUri(uriStr) }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val player = exoPlayer ?: return
            val preservedPos = when {
                !resumeVerifiedForCurrentItem && pendingResumePosMs > 2_000L -> pendingResumePosMs
                else -> maxOf(player.currentPosition, _positionMs.value).coerceAtLeast(0L)
            }
            val currentUri = player.currentMediaItem?.localConfiguration?.uri

            // Step 1: Auto-fallback from HW+/HW to SW (FFmpeg) without losing timeline position
            if (!triedSwFallbackForItem && _decoderChoice.value != DecoderChoice.SW) {
                triedSwFallbackForItem = true
                isOpeningPlaylist = true
                hasReadyPosition = false
                resumeVerifiedForCurrentItem = false
                pendingResumeUri = _currentUri.value
                pendingResumePosMs = preservedPos
                _positionMs.value = preservedPos
                applyDecoderChoice(DecoderChoice.SW, persist = false)
                player.seekTo(preservedPos)
                player.prepare()
                player.playWhenReady = true
                showToast("Auto-switched to SW (FFmpeg) decoder")
                return
            }

            // Step 2: Auto-fallback to NextLib FFmpeg container extractor for tricky AVI/MKV/FLV files
            if (!triedFfmpegExtractorForItem && currentUri != null &&
                currentUri.scheme != "http" && currentUri.scheme != "https" &&
                dataSourceFactory != null
            ) {
                triedFfmpegExtractorForItem = true
                val item = player.currentMediaItem ?: return
                runCatching {
                    isOpeningPlaylist = true
                    hasReadyPosition = false
                    resumeVerifiedForCurrentItem = false
                    pendingResumeUri = _currentUri.value
                    pendingResumePosMs = preservedPos
                    _positionMs.value = preservedPos
                    val source = FfmpegMediaSourceFactory(dataSourceFactory!!).createMediaSource(item)
                    player.setMediaSource(source, preservedPos)
                    player.prepare()
                    player.playWhenReady = true
                    showToast("Using FFmpeg container reader")
                    return
                }
            }

            isOpeningPlaylist = false
            showToast("Playback error: ${error.errorCodeName.replace('_', ' ').lowercase()}")
        }
    }

    /** Loads a single URI or full folder playlist into the player queue for gapless Next/Previous. */
    fun openPlaylist(
        videos: List<VideoItem>,
        startIndex: Int,
        initialTitleOverride: String? = null,
    ) {
        scope.launch {
            currentSettings = settingsRepository.settingsFlow.first()
            stateStore.ensureLoaded()

            val player = getOrCreatePlayer()
            isOpeningPlaylist = true
            hasReadyPosition = false
            currentQueue = videos
            triedSwFallbackForItem = false
            triedFfmpegExtractorForItem = false
            _abRepeat.value = AbRepeatState()

            val safeIndex = startIndex.coerceIn(0, (videos.size - 1).coerceAtLeast(0))
            val startVideo = videos.getOrNull(safeIndex) ?: run {
                isOpeningPlaylist = false
                return@launch
            }
            val savedState = stateStore.getState(startVideo.contentUri)

            val resumePos = if (currentSettings.rememberPosition &&
                savedState != null && !savedState.completed && savedState.positionMs > 2_000L
            ) {
                savedState.positionMs
            } else {
                0L
            }

            pendingResumeUri = startVideo.contentUri
            pendingResumePosMs = resumePos
            resumeVerifiedForCurrentItem = resumePos <= 2_000L
            pendingAudioRestoreUri = startVideo.contentUri

            _currentUri.value = startVideo.contentUri
            _currentTitle.value = initialTitleOverride?.takeIf { it.isNotBlank() } ?: startVideo.fileName
            _positionMs.value = resumePos
            if (savedState != null && savedState.durationMs > 0L) {
                _durationMs.value = savedState.durationMs
            }

            // Record as most recently played immediately for red highlight in library & folders
            stateStore.updateState(
                startVideo.contentUri,
                markAsLastPlayed = !com.redplay.player.core.util.VaultAuthGate.isPrivateVaultUri(startVideo.contentUri),
            ) {
                it.copy(lastPlayedAtMs = System.currentTimeMillis())
            }

            // Stop prior item cleanly before applying decoder choice so DecoderManager never wipes resumePos
            player.stop()

            val preferredDecoder = savedState?.decoderChoice ?: currentSettings.defaultDecoder
            applyDecoderChoice(preferredDecoder, persist = false)

            val mediaItems = videos.map { video ->
                val savedSubs = currentExternalSubs[video.contentUri].orEmpty()
                MediaItem.Builder()
                    .setMediaId(video.id)
                    .setUri(Uri.parse(video.contentUri))
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(
                                if (video.contentUri == startVideo.contentUri && !initialTitleOverride.isNullOrBlank()) {
                                    initialTitleOverride
                                } else {
                                    video.fileName
                                },
                            )
                            .build(),
                    )
                    .setSubtitleConfigurations(savedSubs)
                    .build()
            }

            player.setMediaItems(mediaItems, safeIndex, resumePos)
            _hasPrevious.value = safeIndex > 0
            _hasNext.value = safeIndex < mediaItems.lastIndex

            val savedSpeed = savedState?.playbackSpeed ?: 1.0f
            setPlaybackSpeed(savedSpeed, persist = false)
            _subtitleDelayMs.value = savedState?.subtitleDelayMs ?: 0L
            player.subtitleDelayMilliseconds = _subtitleDelayMs.value

            player.repeatMode = if (currentSettings.autoPlayNext) {
                when (_repeatMode.value) {
                    RepeatModeChoice.OFF -> Player.REPEAT_MODE_OFF
                    RepeatModeChoice.ONE -> Player.REPEAT_MODE_ONE
                    RepeatModeChoice.ALL -> Player.REPEAT_MODE_ALL
                }
            } else {
                Player.REPEAT_MODE_OFF
            }

            player.prepare()
            player.playWhenReady = true
            if (resumePos > 2_000L) {
                showToast("Resumed at ${Formatters.formatDurationFull(resumePos)}")
            }
        }
    }

    /** Opens a direct URI from `ACTION_VIEW` or Network Stream dialog. */
    fun openExternalUri(uri: Uri, title: String) {
        val item = VideoItem(
            id = uri.toString(),
            contentUri = uri.toString(),
            title = title,
            fileName = title,
            folderName = if (uri.scheme == "http" || uri.scheme == "https" || uri.scheme == "rtsp") "Stream" else "External",
            bucketId = "external",
            folderPath = uri.scheme.orEmpty(),
            durationMs = 0L,
            sizeBytes = 0L,
            width = 0,
            height = 0,
            mimeType = "video/*",
            dateAddedSec = System.currentTimeMillis() / 1000L,
            dateModifiedSec = System.currentTimeMillis() / 1000L,
        )
        openPlaylist(listOf(item), 0, title)
    }

    fun togglePlayPause() {
        val player = exoPlayer ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
            player.play()
        }
    }

    fun pause() {
        exoPlayer?.pause()
    }

    fun play() {
        exoPlayer?.play()
    }

    fun seekTo(positionMs: Long, exact: Boolean = false) {
        val player = exoPlayer ?: return
        val clamped = positionMs.coerceIn(0L, player.duration.coerceAtLeast(0L))
        pendingResumePosMs = 0L
        resumeVerifiedForCurrentItem = true
        player.setSeekParameters(if (exact) SeekParameters.EXACT else SeekParameters.CLOSEST_SYNC)
        player.seekTo(clamped)
        _positionMs.value = clamped
        if (exact) {
            mainHandler.postDelayed({
                exoPlayer?.setSeekParameters(SeekParameters.CLOSEST_SYNC)
            }, 300L)
        }
    }

    fun seekBy(deltaMs: Long) {
        val player = exoPlayer ?: return
        seekTo(player.currentPosition + deltaMs, exact = true)
    }

    fun skipPrevious() {
        val player = exoPlayer ?: return
        if (player.currentPosition > 4_000L || !player.hasPreviousMediaItem()) {
            player.seekTo(0L)
        } else {
            player.seekToPreviousMediaItem()
        }
    }

    fun skipNext() {
        val player = exoPlayer ?: return
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
        }
    }

    fun setPlaybackSpeed(speed: Float, persist: Boolean = true) {
        val clamped = speed.coerceIn(0.25f, 4.0f)
        _playbackSpeed.value = clamped
        exoPlayer?.playbackParameters = PlaybackParameters(clamped, 1.0f)
        if (persist) {
            val key = _currentUri.value
            if (key.isNotEmpty()) {
                scope.launch {
                    stateStore.updateState(key) { it.copy(playbackSpeed = clamped) }
                }
            }
        }
    }

    fun cycleDecoder() {
        val next = _decoderChoice.value.next()
        applyDecoderChoice(next, persist = true)
        showToast("Decoder: ${next.label} — ${next.description}")
    }

    fun applyDecoderChoice(choice: DecoderChoice, persist: Boolean = true) {
        _decoderChoice.value = choice
        val mode = mapDecoderMode(choice)
        val manager = decoderManager
        if (manager != null && exoPlayer != null) {
            runCatching {
                if (manager.videoMode != mode) manager.selectVideoDecoder(mode)
                if (manager.audioMode != mode) manager.selectAudioDecoder(mode)
            }
        }
        _activeDecoderBadge.value = choice.label
        if (persist) {
            val key = _currentUri.value
            if (key.isNotEmpty()) {
                scope.launch {
                    stateStore.updateState(key) { it.copy(decoderChoice = choice) }
                }
            }
        }
    }

    private fun mapDecoderMode(choice: DecoderChoice): DecoderMode = when (choice) {
        DecoderChoice.HW_PLUS -> DecoderMode.AUTO
        DecoderChoice.HW -> DecoderMode.SYSTEM
        DecoderChoice.SW -> DecoderMode.FFMPEG
    }

    private fun updateActiveDecoderBadge() {
        val active = decoderManager?.activeVideoMode
        _activeDecoderBadge.value = when (_decoderChoice.value) {
            DecoderChoice.SW -> "SW"
            DecoderChoice.HW -> if (active == DecoderMode.FFMPEG) "SW" else "HW"
            DecoderChoice.HW_PLUS -> if (active == DecoderMode.FFMPEG) "SW" else "HW+"
        }
    }

    fun selectAudioTrack(track: SelectableTrack) {
        val player = exoPlayer ?: return
        val selector = trackSelector ?: return
        val group = player.currentTracks.groups.getOrNull(track.groupIndex) ?: return
        selector.parameters = selector.buildUponParameters()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, track.trackIndex))
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .build()

        val key = _currentUri.value
        if (key.isNotEmpty()) {
            scope.launch {
                stateStore.updateState(key) {
                    it.copy(audioTrackId = track.id, audioLanguage = track.language)
                }
            }
        }
        showToast("Audio: ${track.label}")
    }

    fun selectSubtitleTrack(track: SelectableTrack?) {
        val player = exoPlayer ?: return
        val selector = trackSelector ?: return
        if (track == null) {
            _subtitlesDisabled.value = true
            selector.parameters = selector.buildUponParameters()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
            showToast("Subtitles off")
        } else {
            val group = player.currentTracks.groups.getOrNull(track.groupIndex) ?: return
            _subtitlesDisabled.value = false
            selector.parameters = selector.buildUponParameters()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, track.trackIndex))
                .build()
            showToast("Subtitles: ${track.label}")
        }
        val key = _currentUri.value
        if (key.isNotEmpty()) {
            scope.launch {
                stateStore.updateState(key) {
                    it.copy(subtitleTrackId = track?.id, subtitleLanguage = track?.language)
                }
            }
        }
    }

    fun addExternalSubtitle(uri: Uri) {
        val player = exoPlayer ?: return
        val current = player.currentMediaItem ?: return
        val subConfig = SubtitleHelper.buildExternalSubtitleConfig(context, uri)
        val uriKey = _currentUri.value
        val updatedSubs = currentExternalSubs[uriKey].orEmpty() + subConfig
        currentExternalSubs = currentExternalSubs + (uriKey to updatedSubs)

        val pos = player.currentPosition
        val wasPlaying = player.isPlaying
        val rebuilt = current.buildUpon().setSubtitleConfigurations(updatedSubs).build()
        val index = player.currentMediaItemIndex
        player.replaceMediaItem(index, rebuilt)
        player.seekTo(index, pos)
        player.playWhenReady = wasPlaying

        _subtitlesDisabled.value = false
        trackSelector?.let { sel ->
            sel.parameters = sel.buildUponParameters()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .build()
        }
        scope.launch {
            stateStore.updateState(uriKey) { it.copy(externalSubtitleUri = uri.toString()) }
        }
        showToast("Loaded subtitle: ${subConfig.label}")
    }

    fun adjustSubtitleDelay(deltaMs: Long) {
        setSubtitleDelay(_subtitleDelayMs.value + deltaMs)
    }

    fun setSubtitleDelay(delayMs: Long) {
        val clamped = delayMs.coerceIn(-30_000L, 30_000L)
        _subtitleDelayMs.value = clamped
        exoPlayer?.subtitleDelayMilliseconds = clamped
        val key = _currentUri.value
        if (key.isNotEmpty()) {
            scope.launch {
                stateStore.updateState(key) { it.copy(subtitleDelayMs = clamped) }
            }
        }
    }

    fun cycleRepeatMode() {
        val next = _repeatMode.value.next()
        _repeatMode.value = next
        exoPlayer?.repeatMode = when (next) {
            RepeatModeChoice.OFF -> Player.REPEAT_MODE_OFF
            RepeatModeChoice.ONE -> Player.REPEAT_MODE_ONE
            RepeatModeChoice.ALL -> Player.REPEAT_MODE_ALL
        }
        showToast("Loop: ${next.label}")
    }

    fun cycleAbRepeat() {
        val pos = exoPlayer?.currentPosition ?: 0L
        val next = _abRepeat.value.advance(pos)
        _abRepeat.value = next
        val msg = when {
            next.startMs == null -> "A–B repeat cleared"
            next.endMs == null -> "Point A set at ${Formatters.formatDurationFull(next.startMs)}"
            else -> "A–B: ${Formatters.formatDurationBadge(next.startMs)} → ${Formatters.formatDurationBadge(next.endMs)}"
        }
        showToast(msg)
    }

    fun toggleBackgroundPlay(): Boolean {
        val next = !_backgroundPlayEnabled.value
        _backgroundPlayEnabled.value = next
        showToast(if (next) "Background play ON" else "Background play OFF")
        return next
    }

    fun toggleEnhance() {
        val next = !_enhanceEnabled.value
        _enhanceEnabled.value = next
        showToast(if (next) "Clarity Enhance ON" else "Clarity Enhance OFF")
    }

    fun toggleNightMode() {
        val next = !_nightModeEnabled.value
        _nightModeEnabled.value = next
        showToast(if (next) "Night mode ON" else "Night mode OFF")
    }

    fun toggleMirror() {
        val next = !_mirrorEnabled.value
        _mirrorEnabled.value = next
        showToast(if (next) "Mirror ON" else "Mirror OFF")
    }

    fun setSleepTimerMinutes(minutes: Int?) {
        sleepTimerJob?.cancel()
        _sleepEndOfVideo.value = false
        _sleepRemainingMinutes.value = minutes
        if (minutes == null) {
            showToast("Sleep timer off")
            return
        }
        showToast("Sleep timer set for ${minutes}m")
        sleepTimerJob = scope.launch {
            var remaining = minutes
            while (remaining > 0) {
                delay(60_000L)
                remaining--
                _sleepRemainingMinutes.value = remaining
            }
            _sleepRemainingMinutes.value = null
            pause()
            showToast("Sleep timer paused playback")
        }
    }

    fun setSleepEndOfVideo() {
        sleepTimerJob?.cancel()
        _sleepRemainingMinutes.value = null
        _sleepEndOfVideo.value = true
        showToast("Will pause at end of video")
    }

    fun showToast(message: String) {
        _statusToast.value = message
        toastClearJob?.cancel()
        toastClearJob = scope.launch {
            delay(2_200L)
            _statusToast.value = null
        }
    }

    private fun parseTracks(tracks: Tracks) {
        val audio = mutableListOf<SelectableTrack>()
        val subs = mutableListOf<SelectableTrack>()
        var anySubSelected = false

        tracks.groups.forEachIndexed { groupIdx, group ->
            when (group.type) {
                C.TRACK_TYPE_AUDIO -> {
                    for (tIdx in 0 until group.length) {
                        val fmt = group.getTrackFormat(tIdx)
                        val lang = fmt.language?.let { Formatters.formatLanguageName(it) }
                        val codec = Formatters.friendlyCodecName(fmt.sampleMimeType)
                        val ch = Formatters.formatChannels(fmt.channelCount)
                        val label = fmt.label?.takeIf { it.isNotBlank() }
                            ?: listOfNotNull(lang, codec, ch.takeIf { it.isNotEmpty() }).joinToString(" • ")
                                .ifEmpty { "Track ${audio.size + 1}" }
                        audio.add(
                            SelectableTrack(
                                id = fmt.id ?: "a_${groupIdx}_$tIdx",
                                groupIndex = groupIdx,
                                trackIndex = tIdx,
                                label = label,
                                language = fmt.language,
                                codec = codec,
                                channels = fmt.channelCount,
                                isSelected = group.isTrackSelected(tIdx),
                                isSupported = group.isTrackSupported(tIdx),
                            ),
                        )
                    }
                }

                C.TRACK_TYPE_TEXT -> {
                    for (tIdx in 0 until group.length) {
                        val fmt = group.getTrackFormat(tIdx)
                        val isSel = group.isTrackSelected(tIdx)
                        if (isSel) anySubSelected = true
                        val lang = fmt.language?.let { Formatters.formatLanguageName(it) }
                        val codec = Formatters.friendlyCodecName(fmt.sampleMimeType)
                        val label = fmt.label?.takeIf { it.isNotBlank() }
                            ?: listOfNotNull(lang, codec).joinToString(" • ")
                                .ifEmpty { "Subtitle ${subs.size + 1}" }
                        subs.add(
                            SelectableTrack(
                                id = fmt.id ?: "s_${groupIdx}_$tIdx",
                                groupIndex = groupIdx,
                                trackIndex = tIdx,
                                label = label,
                                language = fmt.language,
                                codec = codec,
                                isSelected = isSel,
                                isSupported = group.isTrackSupported(tIdx),
                            ),
                        )
                    }
                }
            }
        }
        _audioTracks.value = audio
        _subtitleTracks.value = subs
        _subtitlesDisabled.value = !anySubSelected && subs.isNotEmpty()
    }

    private fun maybeRestorePendingAudioTrack() {
        val uriKey = pendingAudioRestoreUri ?: return
        if (!currentSettings.rememberAudioTrack) {
            pendingAudioRestoreUri = null
            return
        }
        val tracks = _audioTracks.value
        if (tracks.isEmpty()) return
        pendingAudioRestoreUri = null
        val saved = stateStore.getState(uriKey) ?: return
        if (saved.audioTrackId == null && saved.audioLanguage == null) return
        if (tracks.size <= 1) return
        val match = tracks.firstOrNull {
            (saved.audioTrackId != null && it.id == saved.audioTrackId) ||
                (saved.audioLanguage != null && it.language == saved.audioLanguage)
        }
        if (match != null && !match.isSelected) {
            selectAudioTrack(match)
        }
    }

    private fun refreshStreamInfo() {
        val player = exoPlayer ?: return
        val vFmt: Format? = player.videoFormat
        val aFmt: Format? = player.audioFormat
        val vSize = player.videoSize
        val res = if (vSize.width > 0 && vSize.height > 0) "${vSize.width} × ${vSize.height}" else "Unknown"
        val fps = if (vFmt != null && vFmt.frameRate > 0f) String.format("%.2f fps", vFmt.frameRate) else "—"
        val container = _currentTitle.value.substringAfterLast('.', "").uppercase().ifEmpty { "Stream" }
        _streamInfo.value = StreamInfo(
            title = _currentTitle.value,
            uri = _currentUri.value,
            container = container,
            resolution = res,
            videoCodec = Formatters.friendlyCodecName(vFmt?.sampleMimeType),
            frameRate = fps,
            audioCodec = Formatters.friendlyCodecName(aFmt?.sampleMimeType),
            audioChannels = Formatters.formatChannels(aFmt?.channelCount).ifEmpty { "—" },
            activeDecoderLabel = "${_activeDecoderBadge.value} (${decoderManager?.activeVideoMode?.name ?: "AUTO"})",
            durationMs = player.duration.coerceAtLeast(0L),
            bitrateKbps = ((vFmt?.bitrate ?: 0) + (aFmt?.bitrate ?: 0)).coerceAtLeast(0) / 1000,
        )
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            var tick = 0
            while (true) {
                val player = exoPlayer
                if (player != null) {
                    val ready = hasReadyPosition && !isOpeningPlaylist && resumeVerifiedForCurrentItem
                    val dur = player.duration.coerceAtLeast(0L)
                    if (dur > 0L) _durationMs.value = dur
                    _bufferedPositionMs.value = player.bufferedPosition.coerceAtLeast(0L)

                    if (ready && player.playbackState != Player.STATE_IDLE) {
                        val pos = player.currentPosition.coerceAtLeast(0L)
                        // Prevent transient 0L reads during buffering/seek from flashing the seekbar back to 00:00:00
                        if (pos > 0L || pendingResumePosMs <= 2_000L || player.playbackState == Player.STATE_ENDED) {
                            _positionMs.value = pos
                        }

                        val ab = _abRepeat.value
                        if (ab.isActive && pos >= (ab.endMs ?: Long.MAX_VALUE)) {
                            player.seekTo(ab.startMs ?: 0L)
                        }

                        tick++
                        if (tick % 20 == 0 && player.isPlaying) {
                            persistCurrentState()
                        }
                    }
                }
                delay(200L)
            }
        }
    }

    fun persistCurrentState() {
        val player = exoPlayer ?: return
        val key = _currentUri.value
        if (key.isEmpty()) return
        // Never wipe a valid saved resume position while opening, buffering before READY, or unverified
        if (isOpeningPlaylist || !hasReadyPosition || !resumeVerifiedForCurrentItem) return
        if (player.playbackState == Player.STATE_IDLE) return

        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = player.duration.coerceAtLeast(0L)
        if (pos == 0L && pendingResumePosMs > 2_000L && player.playbackState != Player.STATE_ENDED) return
        val done = dur > 0L && pos >= (dur * 0.96).toLong()
        scope.launch {
            stateStore.updateState(
                key,
                markAsLastPlayed = !com.redplay.player.core.util.VaultAuthGate.isPrivateVaultUri(key),
            ) {
                it.copy(
                    positionMs = if (done) 0L else pos,
                    durationMs = if (dur > 0L) dur else it.durationMs,
                    lastPlayedAtMs = System.currentTimeMillis(),
                    completed = done,
                )
            }
        }
    }

    fun stopAndRelease() {
        persistCurrentState()
        progressJob?.cancel()
        sleepTimerJob?.cancel()
        toastClearJob?.cancel()
        decoderManager?.detach()
        decoderManager = null
        audioEnhancer.release()
        exoPlayer?.removeListener(playerListener)
        exoPlayer?.release()
        exoPlayer = null
        trackSelector = null
        _isPlaying.value = false
    }
}
