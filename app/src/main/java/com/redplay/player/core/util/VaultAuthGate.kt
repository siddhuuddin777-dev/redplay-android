package com.redplay.player.core.util

import com.redplay.player.core.model.VideoItem

/** Lifecycle events that must immediately re-lock the Private Folder. */
enum class VaultLockEvent {
    ON_PAUSE,
    ON_STOP,
    SCREEN_OFF,
    ROUTE_EXIT,
    MANUAL_LOCK,
}

/**
 * Pure, testable authorization gate ensuring privacy actions and vault unlock
 * execute strictly after strong biometric verification succeeds.
 */
object VaultAuthGate {

    /** Runs [action] ONLY when [authenticated] is true; otherwise performs no state change. */
    inline fun runIfAuthenticated(authenticated: Boolean, action: () -> Unit): Boolean {
        if (!authenticated) return false
        action()
        return true
    }

    /** Every background, screen-off, route-exit, or manual lock event immediately locks the vault. */
    fun shouldLockOnEvent(event: VaultLockEvent): Boolean = when (event) {
        VaultLockEvent.ON_PAUSE,
        VaultLockEvent.ON_STOP,
        VaultLockEvent.SCREEN_OFF,
        VaultLockEvent.ROUTE_EXIT,
        VaultLockEvent.MANUAL_LOCK,
        -> true
    }

    /** Returns true if a URI or path belongs inside RedPlay's private vault directory. */
    fun isPrivateVaultUri(uri: String?): Boolean {
        if (uri.isNullOrBlank()) return false
        return uri.contains("/private_vault/", ignoreCase = true) ||
            uri.endsWith("/private_vault", ignoreCase = true)
    }

    /** Removes any private-vault videos and hidden source URIs from public Folders, Recents, and Search. */
    fun filterPublicVideos(
        videos: List<VideoItem>,
        hiddenSourceUris: Set<String>,
    ): List<VideoItem> {
        return videos.filterNot { item ->
            item.isVaulted ||
                isPrivateVaultUri(item.contentUri) ||
                item.contentUri in hiddenSourceUris ||
                item.id in hiddenSourceUris
        }
    }
}
