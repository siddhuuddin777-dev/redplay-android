package com.redplay.player.ui.library

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.redplay.player.core.model.VideoItem
import com.redplay.player.core.model.VideoPlaybackState
import com.redplay.player.ui.theme.RedPlayColors

/**
 * Biometric-first Privacy Folder strictly gated behind BIOMETRIC_STRONG (fingerprint).
 *
 * - Unlock state is hoisted into [MainActivity] so ON_PAUSE, ON_STOP, SCREEN_OFF,
 *   and route exits immediately re-lock the vault and prevent Recents preview leaks.
 * - No PIN fallback bypass button and no unverified reset link are exposed here.
 * - Hidden videos reside in app-internal storage (`filesDir/private_vault/`) with `.nomedia`.
 */
@Composable
fun PrivacyVaultScreen(
    unlocked: Boolean,
    isVaultEnabled: Boolean,
    biometricAvailable: Boolean,
    vaultVideos: List<VideoItem>,
    videoStates: Map<String, VideoPlaybackState>,
    lastPlayedUri: String?,
    onBack: () -> Unit,
    onRequestUnlock: () -> Unit,
    onEnableVault: () -> Unit,
    onLockNow: () -> Unit,
    onPlayVaultVideo: (List<VideoItem>, Int) -> Unit,
    onRestoreVideo: (VideoItem) -> Unit,
    onDeleteVaultVideo: (VideoItem) -> Unit,
) {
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
                IconButton(onClick = onLockNow) {
                    Icon(
                        imageVector = Icons.Rounded.LockOpen,
                        contentDescription = "Lock now",
                        tint = RedPlayColors.AccentRed,
                    )
                }
            }
        }

        if (!unlocked) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(RedPlayColors.AccentRedDim),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (biometricAvailable) Icons.Rounded.Fingerprint else Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = RedPlayColors.AccentRed,
                        modifier = Modifier.size(38.dp),
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))

                val heading = when {
                    !biometricAvailable -> "Fingerprint Enrollment Required"
                    !isVaultEnabled -> "Private Folder Disabled"
                    else -> "Private Folder Locked"
                }
                val description = when {
                    !biometricAvailable ->
                        "Enroll a strong fingerprint (Class 3 biometric) in Android Settings to unlock or manage your Private Folder. Unverified fallback bypasses and silent resets are disabled."
                    !isVaultEnabled ->
                        "Verify your fingerprint to re-enable and access your Private Folder."
                    else ->
                        "Verify your fingerprint to view hidden videos. Automatically locks when leaving this screen or turning off the display."
                }

                Text(
                    text = heading,
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = description,
                    color = RedPlayColors.TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(26.dp))

                if (biometricAvailable) {
                    Button(
                        onClick = if (isVaultEnabled) onRequestUnlock else onEnableVault,
                        colors = ButtonDefaults.buttonColors(containerColor = RedPlayColors.AccentRed),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fingerprint,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isVaultEnabled) "Unlock with Fingerprint" else "Enable & Unlock",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(RedPlayColors.SurfaceCard)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = "Locked • BIOMETRIC_STRONG unavailable",
                            color = RedPlayColors.AccentRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = "FLAG_SECURE active • Screenshots & Recents blocked",
                    color = RedPlayColors.TextMuted,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                )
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
                        textAlign = TextAlign.Center,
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
                            isLastPlayed = video.contentUri == lastPlayedUri,
                            onClick = { onPlayVaultVideo(vaultVideos, idx) },
                            trailing = {
                                IconButton(onClick = { menuOpen = true }) {
                                    Icon(
                                        Icons.Rounded.MoreVert,
                                        contentDescription = "Options",
                                        tint = RedPlayColors.TextSecondary,
                                    )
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
