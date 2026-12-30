package com.redplay.player.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.redplay.player.core.model.VideoItem
import com.redplay.player.core.model.VideoPlaybackState
import com.redplay.player.ui.theme.RedPlayColors

/**
 * Privacy / Lock Folder with optional 4-digit PIN (salted SHA-256) and Biometric unlock.
 * Hidden videos live in app-internal private storage so gallery apps never index them.
 */
@Composable
fun PrivacyVaultScreen(
    hasPin: Boolean,
    biometricEnabled: Boolean,
    biometricAvailable: Boolean,
    vaultVideos: List<VideoItem>,
    videoStates: Map<String, VideoPlaybackState>,
    onBack: () -> Unit,
    onCreatePin: (String) -> Unit,
    onVerifyPin: (String) -> Boolean,
    onTriggerBiometric: (onSuccess: () -> Unit) -> Unit,
    onPlayVaultVideo: (List<VideoItem>, Int) -> Unit,
    onRestoreVideo: (VideoItem) -> Unit,
    onDeleteVaultVideo: (VideoItem) -> Unit,
) {
    var unlocked by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (hasPin && biometricEnabled && biometricAvailable && !unlocked) {
            onTriggerBiometric { unlocked = true }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RedPlayColors.PureBlack)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "Privacy Folder",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (unlocked) {
                IconButton(onClick = {
                    unlocked = false
                    pinInput = ""
                }) {
                    Icon(Icons.Rounded.LockOpen, contentDescription = "Lock now", tint = RedPlayColors.AccentRed)
                }
            }
        }

        if (!unlocked) {
            val heading = when {
                !hasPin && confirmPin == null -> "Create a 4-digit PIN"
                !hasPin && confirmPin != null -> "Confirm your PIN"
                else -> "Enter PIN to unlock"
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = RedPlayColors.AccentRed,
                    modifier = Modifier.size(36.dp),
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(heading, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(16.dp))

                // 4 PIN dots
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    repeat(4) { idx ->
                        val filled = idx < pinInput.length
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(
                                    if (filled) RedPlayColors.AccentRed else RedPlayColors.SurfaceElevated,
                                ),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = errorMsg ?: "",
                    color = RedPlayColors.AccentRed,
                    fontSize = 12.sp,
                    modifier = Modifier.height(18.dp),
                )
                Spacer(modifier = Modifier.height(20.dp))

                // Clean numeric keypad
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                )
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        row.forEach { digit ->
                            KeypadCircleButton(label = digit) {
                                errorMsg = null
                                if (pinInput.length < 4) {
                                    pinInput += digit
                                    if (pinInput.length == 4) {
                                        if (!hasPin) {
                                            if (confirmPin == null) {
                                                confirmPin = pinInput
                                                pinInput = ""
                                            } else if (confirmPin == pinInput) {
                                                onCreatePin(pinInput)
                                                unlocked = true
                                                pinInput = ""
                                                confirmPin = null
                                            } else {
                                                errorMsg = "PINs did not match"
                                                confirmPin = null
                                                pinInput = ""
                                            }
                                        } else {
                                            if (onVerifyPin(pinInput)) {
                                                unlocked = true
                                                pinInput = ""
                                            } else {
                                                errorMsg = "Incorrect PIN"
                                                pinInput = ""
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (hasPin && biometricEnabled && biometricAvailable) {
                        Box(
                            modifier = Modifier
                                .size(66.dp)
                                .clip(CircleShape)
                                .background(RedPlayColors.SurfaceCard)
                                .clickable { onTriggerBiometric { unlocked = true } },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Fingerprint, contentDescription = "Biometric unlock", tint = RedPlayColors.AccentRed)
                        }
                    } else {
                        Spacer(modifier = Modifier.size(66.dp))
                    }

                    KeypadCircleButton(label = "0") {
                        errorMsg = null
                        if (pinInput.length < 4) {
                            pinInput += "0"
                            if (pinInput.length == 4) {
                                if (!hasPin) {
                                    if (confirmPin == null) {
                                        confirmPin = pinInput
                                        pinInput = ""
                                    } else if (confirmPin == pinInput) {
                                        onCreatePin(pinInput)
                                        unlocked = true
                                        pinInput = ""
                                        confirmPin = null
                                    } else {
                                        errorMsg = "PINs did not match"
                                        confirmPin = null
                                        pinInput = ""
                                    }
                                } else {
                                    if (onVerifyPin(pinInput)) {
                                        unlocked = true
                                        pinInput = ""
                                    } else {
                                        errorMsg = "Incorrect PIN"
                                        pinInput = ""
                                    }
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(66.dp)
                            .clip(CircleShape)
                            .clickable {
                                if (pinInput.isNotEmpty()) pinInput = pinInput.dropLast(1)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = "Delete", tint = Color.White)
                    }
                }
            }
        } else {
            if (vaultVideos.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Your private folder is empty.\nUse the 3-dot menu on any video to move it here.",
                        color = RedPlayColors.TextSecondary,
                        fontSize = 14.sp,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    itemsIndexed(vaultVideos, key = { _, item -> item.id }) { idx, video ->
                        val progress = videoStates[video.contentUri]?.progressFraction ?: 0f
                        var menuOpen by remember { mutableStateOf(false) }
                        VideoRowItem(
                            video = video,
                            progressFraction = progress,
                            onClick = { onPlayVaultVideo(vaultVideos, idx) },
                            trailing = {
                                IconButton(onClick = { menuOpen = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "Options", tint = RedPlayColors.TextSecondary)
                                    DropdownMenu(
                                        expanded = menuOpen,
                                        onDismissRequest = { menuOpen = false },
                                        modifier = Modifier.background(RedPlayColors.SurfaceElevated),
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Restore to Movies/RedPlay", color = Color.White) },
                                            onClick = {
                                                menuOpen = false
                                                onRestoreVideo(video)
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Delete permanently", color = RedPlayColors.AccentRed) },
                                            onClick = {
                                                menuOpen = false
                                                onDeleteVaultVideo(video)
                                            },
                                        )
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KeypadCircleButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(66.dp)
            .clip(CircleShape)
            .background(RedPlayColors.SurfaceCard)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}
