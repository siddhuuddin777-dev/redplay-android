package com.redplay.player

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Rational
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.redplay.player.core.model.OrientationMode
import com.redplay.player.core.model.VideoItem
import com.redplay.player.core.util.VaultAuthGate
import com.redplay.player.core.util.VaultLockEvent
import com.redplay.player.playback.PlaybackService
import com.redplay.player.ui.player.PlayerScreen
import com.redplay.player.ui.theme.RedPlayTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Dedicated edge-to-edge video player Activity supporting:
 * - Landscape-first classic MX Player layout on Nothing Phone (4a) 120Hz AMOLED.
 * - Direct ACTION_VIEW intents from File Manager, Telegram, WhatsApp, Downloads, and web URLs.
 * - Native Android Picture-in-Picture with Play/Pause RemoteAction (disabled for private vault videos).
 * - Seamless transition to PlaybackService background audio playback (disabled for private vault videos).
 * - Strict FLAG_SECURE + immediate stop/finish on background or screen-off for private vault videos.
 */
class PlayerActivity : ComponentActivity() {

    private var isInPipMode by mutableStateOf(false)
    private var orientationMode = OrientationMode.SENSOR_LANDSCAPE
    private var isVaultedPlayback = false

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == ACTION_PIP_TOGGLE_PLAY) {
                (application as RedPlayApp).redPlayEngine.togglePlayPause()
                updatePipParams()
            }
        }
    }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF &&
                isVaultedPlayback &&
                VaultAuthGate.shouldLockOnEvent(VaultLockEvent.SCREEN_OFF)
            ) {
                lockAndClosePrivatePlayback()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val app = application as RedPlayApp
        ContextCompat.registerReceiver(
            this,
            pipReceiver,
            IntentFilter(ACTION_PIP_TOGGLE_PLAY),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        lifecycleScope.launch {
            val settings = app.settingsRepository.settingsFlow.first()
            orientationMode = settings.defaultOrientation
            applyOrientation(orientationMode)
        }

        handleIncomingIntent(intent)

        setContent {
            RedPlayTheme {
                PlayerScreen(
                    engine = app.redPlayEngine,
                    settingsRepository = app.settingsRepository,
                    isInPipMode = isInPipMode,
                    onBack = { finish() },
                    onOpenSettings = {
                        startActivity(
                            Intent(this, MainActivity::class.java).apply {
                                putExtra(MainActivity.EXTRA_OPEN_SETTINGS, true)
                            },
                        )
                    },
                    onCycleRotation = {
                        orientationMode = orientationMode.next()
                        applyOrientation(orientationMode)
                        app.redPlayEngine.showToast("Orientation: ${orientationMode.label}")
                    },
                    onEnterPip = { enterPip() },
                    onSetBrightness = { level ->
                        val attrs = window.attributes
                        attrs.screenBrightness = level.coerceIn(0.01f, 1.0f)
                        window.attributes = attrs
                    },
                    getCurrentBrightness = {
                        val b = window.attributes.screenBrightness
                        if (b in 0f..1f) b else 0.5f
                    },
                    onToggleBackgroundService = { enabled ->
                        if (isVaultedPlayback && enabled) {
                            Toast.makeText(
                                this,
                                "Background play is disabled for private videos",
                                Toast.LENGTH_SHORT,
                            ).show()
                        } else if (enabled) {
                            startPlaybackService()
                        } else {
                            stopService(Intent(this, PlaybackService::class.java))
                        }
                    },
                    onReapplyImmersive = { hideSystemBars() },
                )
            }
        }

        hideSystemBars()
        window.decorView.post { hideSystemBars() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        intent ?: return
        val app = application as RedPlayApp
        val queueUris = intent.getStringArrayListExtra(EXTRA_QUEUE_URIS)
        val dataUri: Uri? = intent.data
        isVaultedPlayback = intent.getBooleanExtra(EXTRA_VAULTED, false) ||
            queueUris.orEmpty().any { VaultAuthGate.isPrivateVaultUri(it) } ||
            VaultAuthGate.isPrivateVaultUri(dataUri?.toString())

        if (isVaultedPlayback) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            stopService(Intent(this, PlaybackService::class.java))
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }

        // Case 1: Launched from Library / Folder with full playlist
        val queueTitles = intent.getStringArrayListExtra(EXTRA_QUEUE_TITLES)
        val queueDurations = intent.getLongArrayExtra(EXTRA_QUEUE_DURATIONS)
        if (!queueUris.isNullOrEmpty()) {
            val startIndex = intent.getIntExtra(EXTRA_START_INDEX, 0)
            val videos = queueUris.mapIndexed { idx, uriStr ->
                val title = queueTitles?.getOrNull(idx) ?: uriStr.substringAfterLast('/')
                VideoItem(
                    id = uriStr,
                    contentUri = uriStr,
                    title = title,
                    fileName = title,
                    folderName = "Library",
                    bucketId = "queue",
                    folderPath = "",
                    durationMs = queueDurations?.getOrNull(idx)?.coerceAtLeast(0L) ?: 0L,
                    sizeBytes = 0L,
                    width = 0,
                    height = 0,
                    mimeType = "video/*",
                    dateAddedSec = 0L,
                    dateModifiedSec = 0L,
                    isVaulted = isVaultedPlayback,
                )
            }
            app.redPlayEngine.openPlaylist(videos, startIndex)
            return
        }

        // Case 2: External ACTION_VIEW intent or single URL stream
        if (dataUri != null) {
            val title = intent.getStringExtra(EXTRA_TITLE)
                ?: resolveDisplayName(dataUri)
                ?: dataUri.lastPathSegment?.substringBefore('?')
                ?: "Video"
            app.redPlayEngine.openExternalUri(dataUri, title)
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        if (uri.scheme == "content") {
            runCatching {
                contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) return c.getString(0)
                }
            }
        }
        return null
    }

    private fun applyOrientation(mode: OrientationMode) {
        requestedOrientation = when (mode) {
            OrientationMode.SENSOR_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            OrientationMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            OrientationMode.AUTO -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        }
        window.decorView.post { hideSystemBars() }
    }

    private fun hideSystemBars() {
        if (isInPipMode) return
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        hideSystemBars()
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        if (isVaultedPlayback) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        hideSystemBars()
    }

    private fun buildPipParams(): PictureInPictureParams {
        val app = application as RedPlayApp
        val size = app.redPlayEngine.videoSize.value
        val raw = com.redplay.player.core.model.VideoGeometry.displayAspectRatio(
            width = size.width,
            height = size.height,
            pixelWidthHeightRatio = size.pixelWidthHeightRatio,
            unappliedRotationDegrees = size.unappliedRotationDegrees,
        )
        val ratio = if (raw > 0f) {
            when {
                raw < 0.5f -> Rational(1, 2)
                raw > 2.3f -> Rational(23, 10)
                else -> Rational((raw * 100).toInt(), 100)
            }
        } else {
            Rational(16, 9)
        }

        val playing = app.redPlayEngine.isPlaying.value
        val actionIntent = PendingIntent.getBroadcast(
            this,
            101,
            Intent(ACTION_PIP_TOGGLE_PLAY).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val iconRes = if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val label = if (playing) "Pause" else "Play"
        val action = RemoteAction(Icon.createWithResource(this, iconRes), label, label, actionIntent)

        return PictureInPictureParams.Builder()
            .setAspectRatio(ratio)
            .setActions(listOf(action))
            .build()
    }

    private fun updatePipParams() {
        if (isVaultedPlayback) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { setPictureInPictureParams(buildPipParams()) }
        }
    }

    private fun enterPip() {
        if (isVaultedPlayback) {
            Toast.makeText(this, "PiP is disabled for private videos", Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { enterPictureInPictureMode(buildPipParams()) }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
    }

    private fun startPlaybackService() {
        if (isVaultedPlayback) return
        val intent = Intent(this, PlaybackService::class.java)
        ContextCompat.startForegroundService(this, intent)
    }

    private fun lockAndClosePrivatePlayback() {
        val app = application as RedPlayApp
        app.redPlayEngine.persistCurrentState()
        app.redPlayEngine.pause()
        stopService(Intent(this, PlaybackService::class.java))
        if (!isFinishing) finish()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isVaultedPlayback) return
        val app = application as RedPlayApp
        if (app.redPlayEngine.isPlaying.value && !app.redPlayEngine.backgroundPlayEnabled.value) {
            enterPip()
        }
    }

    override fun onStop() {
        super.onStop()
        val app = application as RedPlayApp
        app.redPlayEngine.persistCurrentState()
        if (isVaultedPlayback && !isChangingConfigurations && VaultAuthGate.shouldLockOnEvent(VaultLockEvent.ON_STOP)) {
            app.redPlayEngine.pause()
            stopService(Intent(this, PlaybackService::class.java))
            if (!isFinishing) finish()
            return
        }
        if (!isInPictureInPictureMode && !app.redPlayEngine.backgroundPlayEnabled.value && !isChangingConfigurations) {
            app.redPlayEngine.pause()
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipReceiver) }
        runCatching { unregisterReceiver(screenOffReceiver) }
        val app = application as RedPlayApp
        if (!isChangingConfigurations && (isVaultedPlayback || !app.redPlayEngine.backgroundPlayEnabled.value)) {
            app.redPlayEngine.persistCurrentState()
            app.redPlayEngine.pause()
        }
        super.onDestroy()
    }

    companion object {
        const val EXTRA_QUEUE_URIS = "extra_queue_uris"
        const val EXTRA_QUEUE_TITLES = "extra_queue_titles"
        const val EXTRA_QUEUE_DURATIONS = "extra_queue_durations"
        const val EXTRA_START_INDEX = "extra_start_index"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_VAULTED = "extra_vaulted"
        private const val ACTION_PIP_TOGGLE_PLAY = "com.redplay.player.PIP_TOGGLE_PLAY"

        fun createIntent(
            context: Context,
            videos: List<VideoItem>,
            startIndex: Int,
            vaulted: Boolean = false,
        ): Intent = Intent(context, PlayerActivity::class.java).apply {
            putStringArrayListExtra(EXTRA_QUEUE_URIS, ArrayList(videos.map { it.contentUri }))
            putStringArrayListExtra(EXTRA_QUEUE_TITLES, ArrayList(videos.map { it.fileName }))
            putExtra(EXTRA_QUEUE_DURATIONS, videos.map { it.durationMs.coerceAtLeast(0L) }.toLongArray())
            putExtra(EXTRA_START_INDEX, startIndex)
            putExtra(EXTRA_VAULTED, vaulted)
        }

        fun createStreamIntent(context: Context, url: String, title: String? = null): Intent =
            Intent(context, PlayerActivity::class.java).apply {
                data = Uri.parse(url)
                putExtra(EXTRA_TITLE, title?.takeIf { it.isNotBlank() } ?: Uri.parse(url).lastPathSegment?.substringBefore('?') ?: url)
            }
    }
}
