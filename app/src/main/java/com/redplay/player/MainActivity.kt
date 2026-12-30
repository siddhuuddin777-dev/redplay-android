package com.redplay.player

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.redplay.player.core.model.PlayerSettings
import com.redplay.player.core.model.VideoFolder
import com.redplay.player.core.model.VideoItem
import com.redplay.player.core.util.VaultAuthGate
import com.redplay.player.core.util.VaultLockEvent
import com.redplay.player.ui.library.FolderDetailScreen
import com.redplay.player.ui.library.LibraryScreen
import com.redplay.player.ui.library.PrivacyVaultScreen
import com.redplay.player.ui.library.SettingsScreen
import com.redplay.player.ui.theme.RedPlayColors
import com.redplay.player.ui.theme.RedPlayTheme
import kotlinx.coroutines.launch

/**
 * Pure AMOLED main hub hosting Library Folders, Recent Videos, Folder Detail,
 * biometric-first Privacy Vault (BIOMETRIC_STRONG), and Settings. Zero ads, zero bloat.
 */
class MainActivity : FragmentActivity() {

    private var vaultUnlocked by mutableStateOf(false)
    private var showChangePinDialog by mutableStateOf(false)

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF &&
                VaultAuthGate.shouldLockOnEvent(VaultLockEvent.SCREEN_OFF)
            ) {
                lockVaultNow()
            }
        }
    }

    private fun lockVaultNow() {
        vaultUnlocked = false
        showChangePinDialog = false
    }

    override fun onPause() {
        if (VaultAuthGate.shouldLockOnEvent(VaultLockEvent.ON_PAUSE)) {
            lockVaultNow()
        }
        super.onPause()
    }

    override fun onStop() {
        if (VaultAuthGate.shouldLockOnEvent(VaultLockEvent.ON_STOP)) {
            lockVaultNow()
        }
        super.onStop()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenOffReceiver) }
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        val app = application as RedPlayApp
        val startInSettings = intent.getBooleanExtra(EXTRA_OPEN_SETTINGS, false)

        setContent {
            RedPlayTheme {
                val scope = rememberCoroutineScope()
                val navController = rememberNavController()
                val currentEntry by navController.currentBackStackEntryAsState()
                val currentRoute = currentEntry?.destination?.route
                val settings by app.settingsRepository.settingsFlow.collectAsState(initial = PlayerSettings())
                val videoStates by app.videoStateStore.states.collectAsState()
                val lastPlayedUri by app.videoStateStore.lastPlayedUri.collectAsState()
                val downloadRefreshTick by app.youtubeDlManager.libraryRefreshEvent.collectAsState()

                var hasPermission by remember { mutableStateOf(checkVideoPermission()) }
                var isScanning by remember { mutableStateOf(false) }
                var allVideos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
                var folders by remember { mutableStateOf<List<VideoFolder>>(emptyList()) }
                var vaultVideos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
                var hiddenSourceUris by remember { mutableStateOf<Set<String>>(emptySet()) }
                var hasPin by remember { mutableStateOf(app.vaultManager.hasPin()) }
                var pendingVaultRefresh by remember { mutableStateOf(0) }
                var ytDlpVersion by remember { mutableStateOf(app.youtubeDlManager.getInstalledVersion()) }
                var isUpdatingYtDlp by remember { mutableStateOf(false) }
                var ytDlpStatus by remember { mutableStateOf<String?>(null) }

                // Re-lock immediately whenever leaving the Privacy Folder route.
                DisposableEffect(navController) {
                    val listener = NavController.OnDestinationChangedListener { _, destination, _ ->
                        if (destination.route != "vault" &&
                            VaultAuthGate.shouldLockOnEvent(VaultLockEvent.ROUTE_EXIT)
                        ) {
                            lockVaultNow()
                        }
                    }
                    navController.addOnDestinationChangedListener(listener)
                    onDispose { navController.removeOnDestinationChangedListener(listener) }
                }

                // Always keep FLAG_SECURE enforced inside the vault; optionally across the app too.
                LaunchedEffect(currentRoute, settings.hideVaultFromRecents) {
                    if (currentRoute == "vault" || settings.hideVaultFromRecents) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }

                fun rescan() {
                    if (!hasPermission) return
                    scope.launch {
                        isScanning = true
                        app.videoStateStore.ensureLoaded()
                        val hidden = app.vaultManager.getHiddenSourceUris()
                        hiddenSourceUris = hidden
                        val scanned = VaultAuthGate.filterPublicVideos(
                            videos = app.mediaScanner.scanVideos(),
                            hiddenSourceUris = hidden,
                        )
                        allVideos = scanned
                        folders = app.mediaScanner.groupByFolder(scanned)
                        isScanning = false
                    }
                }

                suspend fun refreshVaultState() {
                    vaultVideos = app.vaultManager.listVaultVideos()
                    hiddenSourceUris = app.vaultManager.getHiddenSourceUris()
                }

                val deleteLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartIntentSenderForResult(),
                ) {
                    scope.launch {
                        refreshVaultState()
                        rescan()
                    }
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
                    refreshVaultState()
                    if (hasPermission) rescan()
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
                        refreshVaultState()
                    }
                }

                val publicLastPlayedUri = remember(lastPlayedUri, hiddenSourceUris) {
                    lastPlayedUri?.takeUnless { uri ->
                        VaultAuthGate.isPrivateVaultUri(uri) || uri in hiddenSourceUris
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
                        LibraryScreen(
                            folders = folders,
                            recentVideos = recentVideos,
                            videoStates = videoStates,
                            lastPlayedUri = publicLastPlayedUri,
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
                                lockVaultNow()
                                window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                                pendingVaultRefresh++
                                navController.navigate("vault")
                            },
                            onOpenSettings = { navController.navigate("settings") },
                        )
                    }

                    composable("folder/{bucketId}") { entry ->
                        val bucketId = Uri.decode(entry.arguments?.getString("bucketId").orEmpty())
                        val folder = folders.firstOrNull { it.bucketId == bucketId }
                        if (folder != null) {
                            FolderDetailScreen(
                                folder = folder,
                                videoStates = videoStates,
                                lastPlayedUri = publicLastPlayedUri,
                                onBack = { navController.popBackStack() },
                                onPlayVideo = { queue, index ->
                                    startActivity(PlayerActivity.createIntent(this@MainActivity, queue, index))
                                },
                                onMoveToVault = { item ->
                                    scope.launch {
                                        app.vaultManager.importVideo(item)
                                            .onSuccess { result ->
                                                refreshVaultState()
                                                rescan()
                                                if (!result.originalDeleted &&
                                                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                                                    result.originalSourceUri.scheme == "content"
                                                ) {
                                                    runCatching {
                                                        val pi = MediaStore.createDeleteRequest(
                                                            contentResolver,
                                                            listOf(result.originalSourceUri),
                                                        )
                                                        deleteLauncher.launch(
                                                            IntentSenderRequest.Builder(pi.intentSender).build(),
                                                        )
                                                        Toast.makeText(
                                                            this@MainActivity,
                                                            "Moved to Private Folder — confirm deletion to hide from Gallery",
                                                            Toast.LENGTH_LONG,
                                                        ).show()
                                                    }.onFailure {
                                                        Toast.makeText(
                                                            this@MainActivity,
                                                            "Moved to Private Folder",
                                                            Toast.LENGTH_SHORT,
                                                        ).show()
                                                    }
                                                } else {
                                                    Toast.makeText(
                                                        this@MainActivity,
                                                        "Moved to Private Folder",
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                }
                                            }
                                            .onFailure { err ->
                                                Toast.makeText(
                                                    this@MainActivity,
                                                    "Failed: ${err.message}",
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                    }
                                },
                                onDeleteVideo = { deleteMediaItem(it) },
                            )
                        } else {
                            LaunchedEffect(Unit) { navController.popBackStack() }
                        }
                    }

                    composable("vault") { entry ->
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        val biometricAvailable = isStrongBiometricAvailable()

                        LaunchedEffect(entry.id) {
                            if (!vaultUnlocked && settings.vaultEnabled && biometricAvailable) {
                                requireStrongFingerprint(
                                    title = "Unlock Privacy Folder",
                                    subtitle = "Verify your fingerprint to view hidden videos",
                                    onAuthenticated = { vaultUnlocked = true },
                                )
                            }
                        }

                        PrivacyVaultScreen(
                            unlocked = vaultUnlocked,
                            isVaultEnabled = settings.vaultEnabled,
                            biometricAvailable = biometricAvailable,
                            vaultVideos = vaultVideos,
                            videoStates = videoStates,
                            lastPlayedUri = lastPlayedUri,
                            onBack = {
                                lockVaultNow()
                                navController.popBackStack()
                            },
                            onRequestUnlock = {
                                requireStrongFingerprint(
                                    title = "Unlock Privacy Folder",
                                    subtitle = "Verify your fingerprint to view hidden videos",
                                    onAuthenticated = { vaultUnlocked = true },
                                )
                            },
                            onEnableVault = {
                                requireStrongFingerprint(
                                    title = "Enable Privacy Folder",
                                    subtitle = "Verify your fingerprint to re-enable access",
                                    onAuthenticated = {
                                        scope.launch {
                                            app.settingsRepository.update { it.copy(vaultEnabled = true) }
                                        }
                                        vaultUnlocked = true
                                    },
                                )
                            },
                            onLockNow = {
                                if (VaultAuthGate.shouldLockOnEvent(VaultLockEvent.MANUAL_LOCK)) {
                                    lockVaultNow()
                                }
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
                                            Toast.makeText(
                                                this@MainActivity,
                                                "Restored to Movies/RedPlay",
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                            refreshVaultState()
                                            rescan()
                                        }
                                        .onFailure { err ->
                                            Toast.makeText(
                                                this@MainActivity,
                                                "Restore failed: ${err.message}",
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                }
                            },
                            onDeleteVaultVideo = { item ->
                                scope.launch {
                                    app.vaultManager.deleteVaultVideo(item)
                                    refreshVaultState()
                                    rescan()
                                }
                            },
                        )
                    }

                    composable("settings") {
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
                            onToggleVaultEnabled = { enable ->
                                requireStrongFingerprint(
                                    title = if (enable) "Enable Private Folder" else "Disable Private Folder",
                                    subtitle = "Verify your fingerprint to change Private Folder status",
                                    onAuthenticated = {
                                        if (!enable) lockVaultNow()
                                        scope.launch {
                                            app.settingsRepository.update { it.copy(vaultEnabled = enable) }
                                        }
                                    },
                                )
                            },
                            onToggleBiometric = { enable ->
                                requireStrongFingerprint(
                                    title = if (enable) "Enable Fingerprint Lock" else "Remove Biometric Lock",
                                    subtitle = "Verify your fingerprint to update biometric lock settings",
                                    onAuthenticated = {
                                        scope.launch {
                                            app.settingsRepository.update { it.copy(biometricEnabled = enable) }
                                        }
                                    },
                                )
                            },
                            onToggleHideFromRecents = { enable ->
                                requireStrongFingerprint(
                                    title = if (enable) "Block Recents Preview" else "Allow Library Screenshots",
                                    subtitle = "FLAG_SECURE always remains active inside Private Folder",
                                    onAuthenticated = {
                                        scope.launch {
                                            app.settingsRepository.update { it.copy(hideVaultFromRecents = enable) }
                                        }
                                    },
                                )
                            },
                            onChangeVaultPin = {
                                requireStrongFingerprint(
                                    title = if (hasPin) "Change Privacy PIN" else "Set Backup PIN",
                                    subtitle = "Verify your fingerprint before updating your PIN",
                                    onAuthenticated = {
                                        showChangePinDialog = true
                                    },
                                )
                            },
                            onResetVaultPin = {
                                requireStrongFingerprint(
                                    title = "Reset Privacy PIN",
                                    subtitle = "Verify your fingerprint before clearing your saved PIN",
                                    onAuthenticated = {
                                        app.vaultManager.clearPin()
                                        hasPin = false
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Privacy PIN cleared",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    },
                                )
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }
                }

                if (showChangePinDialog) {
                    ChangePinDialog(
                        onDismiss = { showChangePinDialog = false },
                        onSavePin = { newPin ->
                            app.vaultManager.setPin(newPin)
                            hasPin = true
                            showChangePinDialog = false
                            Toast.makeText(this@MainActivity, "Privacy PIN updated", Toast.LENGTH_SHORT).show()
                        },
                    )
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

    private fun isStrongBiometricAvailable(): Boolean {
        return BiometricManager.from(this)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }

    /**
     * Triggers strict Class 3 fingerprint verification (BIOMETRIC_STRONG only).
     * Never falls back to BIOMETRIC_WEAK, DEVICE_CREDENTIAL, or an unverified PIN button.
     */
    private fun requireStrongFingerprint(
        title: String,
        subtitle: String,
        onAuthenticated: () -> Unit,
    ) {
        if (!isStrongBiometricAvailable()) {
            Toast.makeText(
                this,
                "Enroll a strong fingerprint in Android Settings to manage Private Folder",
                Toast.LENGTH_LONG,
            ).show()
            return
        }
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    VaultAuthGate.runIfAuthenticated(true, onAuthenticated)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_CANCELED
                    ) {
                        Toast.makeText(this@MainActivity, errString, Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onAuthenticationFailed() {
                    Toast.makeText(this@MainActivity, "Fingerprint not recognized", Toast.LENGTH_SHORT).show()
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setNegativeButtonText("Cancel")
            .build()
        prompt.authenticate(info)
    }

    companion object {
        const val EXTRA_OPEN_SETTINGS = "extra_open_settings"
    }
}

@Composable
private fun ChangePinDialog(
    onDismiss: () -> Unit,
    onSavePin: (String) -> Unit,
) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RedPlayColors.SurfaceElevated,
        titleContentColor = Color.White,
        title = { Text("Set Privacy PIN", fontWeight = FontWeight.SemiBold, fontSize = 18.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter a 4–8 digit PIN. Fingerprint verification remains required to unlock or reset.",
                    color = RedPlayColors.TextSecondary,
                    fontSize = 12.sp,
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) pin = it; error = null },
                    label = { Text("New PIN", color = RedPlayColors.TextSecondary) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RedPlayColors.AccentRed,
                        unfocusedBorderColor = RedPlayColors.MatteDivider,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = RedPlayColors.AccentRed,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) confirm = it; error = null },
                    label = { Text("Confirm PIN", color = RedPlayColors.TextSecondary) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RedPlayColors.AccentRed,
                        unfocusedBorderColor = RedPlayColors.MatteDivider,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = RedPlayColors.AccentRed,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error != null) {
                    Text(error!!, color = RedPlayColors.AccentRed, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    when {
                        pin.length !in 4..8 -> error = "PIN must be 4–8 digits"
                        pin != confirm -> error = "PINs do not match"
                        else -> onSavePin(pin)
                    }
                },
            ) {
                Text("Save", color = RedPlayColors.AccentRed, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = RedPlayColors.TextSecondary)
            }
        },
    )
}
