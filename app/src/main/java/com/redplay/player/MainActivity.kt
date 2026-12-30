package com.redplay.player

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.redplay.player.core.model.PlayerSettings
import com.redplay.player.core.model.VideoFolder
import com.redplay.player.core.model.VideoItem
import com.redplay.player.ui.library.FolderDetailScreen
import com.redplay.player.ui.library.LibraryScreen
import com.redplay.player.ui.library.PrivacyVaultScreen
import com.redplay.player.ui.library.SettingsScreen
import com.redplay.player.ui.theme.RedPlayTheme
import kotlinx.coroutines.launch

/**
 * Pure AMOLED main hub hosting Library Folders, Recent Videos, Folder Detail,
 * Privacy Vault (PIN + Biometric), and Settings. Zero ads, zero bloat.
 */
class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as RedPlayApp
        val startInSettings = intent.getBooleanExtra(EXTRA_OPEN_SETTINGS, false)

        setContent {
            RedPlayTheme {
                val scope = rememberCoroutineScope()
                val navController = rememberNavController()
                val settings by app.settingsRepository.settingsFlow.collectAsState(initial = PlayerSettings())
                val videoStates by app.videoStateStore.states.collectAsState()
                val lastPlayedUri by app.videoStateStore.lastPlayedUri.collectAsState()
                val downloadRefreshTick by app.youtubeDlManager.libraryRefreshEvent.collectAsState()

                var hasPermission by remember { mutableStateOf(checkVideoPermission()) }
                var isScanning by remember { mutableStateOf(false) }
                var allVideos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
                var folders by remember { mutableStateOf<List<VideoFolder>>(emptyList()) }
                var vaultVideos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
                var hasPin by remember { mutableStateOf(app.vaultManager.hasPin()) }
                var pendingVaultRefresh by remember { mutableStateOf(0) }
                var ytDlpVersion by remember { mutableStateOf(app.youtubeDlManager.getInstalledVersion()) }
                var isUpdatingYtDlp by remember { mutableStateOf(false) }
                var ytDlpStatus by remember { mutableStateOf<String?>(null) }

                fun rescan() {
                    if (!hasPermission) return
                    scope.launch {
                        isScanning = true
                        app.videoStateStore.ensureLoaded()
                        val scanned = app.mediaScanner.scanVideos()
                        allVideos = scanned
                        folders = app.mediaScanner.groupByFolder(scanned)
                        isScanning = false
                    }
                }

                val deleteLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartIntentSenderForResult(),
                ) {
                    rescan()
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions(),
                ) { result ->
                    val videoKey = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Manifest.permission.READ_MEDIA_VIDEO
                    } else {
                        Manifest.permission.READ_EXTERNAL_STORAGE
                    }
                    hasPermission = result[videoKey] == true || checkVideoPermission()
                    if (hasPermission) rescan()
                }

                fun requestPermissions() {
                    val perms = buildList {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            add(Manifest.permission.READ_MEDIA_VIDEO)
                            add(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            add(Manifest.permission.READ_EXTERNAL_STORAGE)
                        }
                    }.toTypedArray()
                    permissionLauncher.launch(perms)
                }

                fun deleteMediaItem(item: VideoItem) {
                    val uri = Uri.parse(item.contentUri)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && uri.scheme == "content") {
                        runCatching {
                            val pi = MediaStore.createDeleteRequest(contentResolver, listOf(uri))
                            deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                        }.onFailure {
                            Toast.makeText(this@MainActivity, "Delete failed", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        runCatching {
                            contentResolver.delete(uri, null, null)
                            rescan()
                        }
                    }
                }

                LaunchedEffect(Unit) {
                    app.videoStateStore.ensureLoaded()
                    if (hasPermission) rescan()
                    vaultVideos = app.vaultManager.listVaultVideos()
                    if (startInSettings) {
                        navController.navigate("settings")
                    }
                }

                LaunchedEffect(downloadRefreshTick) {
                    if (downloadRefreshTick > 0 && hasPermission) {
                        rescan()
                    }
                }

                LaunchedEffect(pendingVaultRefresh) {
                    if (pendingVaultRefresh > 0) {
                        vaultVideos = app.vaultManager.listVaultVideos()
                    }
                }

                val recentVideos = remember(allVideos, videoStates) {
                    val played = allVideos
                        .mapNotNull { v ->
                            val st = videoStates[v.contentUri]
                            if (st != null && st.lastPlayedAtMs > 0L) v to st.lastPlayedAtMs else null
                        }
                        .sortedByDescending { it.second }
                        .map { it.first }
                    if (played.isNotEmpty()) played.take(12) else allVideos.take(10)
                }

                NavHost(navController = navController, startDestination = "library") {
                    composable("library") {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        LibraryScreen(
                            folders = folders,
                            recentVideos = recentVideos,
                            videoStates = videoStates,
                            lastPlayedUri = lastPlayedUri,
                            youtubeDlManager = app.youtubeDlManager,
                            hasStoragePermission = hasPermission,
                            isScanning = isScanning,
                            useGridForFolders = settings.useGridForFolders,
                            onRequestPermission = { requestPermissions() },
                            onRefresh = { rescan() },
                            onToggleGrid = {
                                scope.launch {
                                    app.settingsRepository.update {
                                        it.copy(useGridForFolders = !it.useGridForFolders)
                                    }
                                }
                            },
                            onOpenFolder = { folder ->
                                navController.navigate("folder/${Uri.encode(folder.bucketId)}")
                            },
                            onPlayVideo = { queue, index ->
                                startActivity(PlayerActivity.createIntent(this@MainActivity, queue, index))
                            },
                            onPlayNetworkUrl = { url, title ->
                                startActivity(PlayerActivity.createStreamIntent(this@MainActivity, url, title))
                            },
                            onOpenVault = {
                                pendingVaultRefresh++
                                navController.navigate("vault")
                            },
                            onOpenSettings = { navController.navigate("settings") },
                        )
                    }

                    composable("folder/{bucketId}") { entry ->
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        val bucketId = Uri.decode(entry.arguments?.getString("bucketId").orEmpty())
                        val folder = folders.firstOrNull { it.bucketId == bucketId }
                        if (folder != null) {
                            FolderDetailScreen(
                                folder = folder,
                                videoStates = videoStates,
                                lastPlayedUri = lastPlayedUri,
                                onBack = { navController.popBackStack() },
                                onPlayVideo = { queue, index ->
                                    startActivity(PlayerActivity.createIntent(this@MainActivity, queue, index))
                                },
                                onMoveToVault = { item ->
                                    scope.launch {
                                        app.vaultManager.importVideo(item)
                                            .onSuccess {
                                                Toast.makeText(this@MainActivity, "Moved to Privacy Folder", Toast.LENGTH_SHORT).show()
                                                pendingVaultRefresh++
                                                rescan()
                                            }
                                            .onFailure { err ->
                                                Toast.makeText(this@MainActivity, "Failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                            }
                                    }
                                },
                                onDeleteVideo = { deleteMediaItem(it) },
                            )
                        } else {
                            LaunchedEffect(Unit) { navController.popBackStack() }
                        }
                    }

                    composable("vault") {
                        if (settings.hideVaultFromRecents) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        }
                        val biometricAvailable = remember {
                            BiometricManager.from(this@MainActivity)
                                .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
                                BiometricManager.BIOMETRIC_SUCCESS
                        }

                        PrivacyVaultScreen(
                            hasPin = hasPin,
                            biometricEnabled = settings.biometricEnabled,
                            biometricAvailable = biometricAvailable,
                            vaultVideos = vaultVideos,
                            videoStates = videoStates,
                            onBack = {
                                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                                navController.popBackStack()
                            },
                            onCreatePin = { pin ->
                                app.vaultManager.setPin(pin)
                                hasPin = true
                            },
                            onVerifyPin = { pin -> app.vaultManager.verifyPin(pin) },
                            onTriggerBiometric = { onSuccess ->
                                showBiometricPrompt(onSuccess)
                            },
                            onPlayVaultVideo = { queue, index ->
                                startActivity(
                                    PlayerActivity.createIntent(this@MainActivity, queue, index, vaulted = true),
                                )
                            },
                            onRestoreVideo = { item ->
                                scope.launch {
                                    app.vaultManager.restoreVideo(item)
                                        .onSuccess {
                                            Toast.makeText(this@MainActivity, "Restored to Movies/RedPlay", Toast.LENGTH_SHORT).show()
                                            pendingVaultRefresh++
                                            rescan()
                                        }
                                        .onFailure { err ->
                                            Toast.makeText(this@MainActivity, "Restore failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                        }
                                }
                            },
                            onDeleteVaultVideo = { item ->
                                scope.launch {
                                    app.vaultManager.deleteVaultVideo(item)
                                    pendingVaultRefresh++
                                }
                            },
                        )
                    }

                    composable("settings") {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        SettingsScreen(
                            settings = settings,
                            hasVaultPin = hasPin,
                            ytDlpVersion = ytDlpVersion,
                            isUpdatingYtDlp = isUpdatingYtDlp,
                            ytDlpStatus = ytDlpStatus,
                            onUpdateYtDlp = {
                                isUpdatingYtDlp = true
                                ytDlpStatus = "Checking for latest yt-dlp…"
                                scope.launch {
                                    app.youtubeDlManager.updateYtDlp()
                                        .onSuccess { msg ->
                                            ytDlpVersion = app.youtubeDlManager.getInstalledVersion()
                                            ytDlpStatus = msg
                                        }
                                        .onFailure { err ->
                                            ytDlpStatus = "Update failed: ${err.message?.take(100)}"
                                        }
                                    isUpdatingYtDlp = false
                                }
                            },
                            onUpdateSettings = { transform ->
                                scope.launch { app.settingsRepository.update(transform) }
                            },
                            onRemoveVaultPin = {
                                app.vaultManager.clearPin()
                                hasPin = false
                                Toast.makeText(this@MainActivity, "Privacy PIN cleared", Toast.LENGTH_SHORT).show()
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }
                }
            }
        }
    }

    private fun checkVideoPermission(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED
    }

    private fun showBiometricPrompt(onSuccess: () -> Unit) {
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Privacy Folder")
            .setSubtitle("Verify your identity to view hidden videos")
            .setNegativeButtonText("Use PIN")
            .build()
        prompt.authenticate(info)
    }

    companion object {
        const val EXTRA_OPEN_SETTINGS = "extra_open_settings"
    }
}
