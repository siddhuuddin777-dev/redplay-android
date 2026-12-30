package com.redplay.player

import com.redplay.player.core.model.VideoItem
import com.redplay.player.core.util.VaultAuthGate
import com.redplay.player.core.util.VaultLockEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultSecurityTest {

    @Test
    fun `unauthenticated reset, change, disable, and unlock actions do nothing`() {
        var pinCleared = false
        var pinChanged = false
        var vaultDisabled = false
        var biometricDisabled = false
        var vaultUnlocked = false

        assertFalse(VaultAuthGate.runIfAuthenticated(false) { pinCleared = true })
        assertFalse(VaultAuthGate.runIfAuthenticated(false) { pinChanged = true })
        assertFalse(VaultAuthGate.runIfAuthenticated(false) { vaultDisabled = true })
        assertFalse(VaultAuthGate.runIfAuthenticated(false) { biometricDisabled = true })
        assertFalse(VaultAuthGate.runIfAuthenticated(false) { vaultUnlocked = true })

        assertFalse(pinCleared)
        assertFalse(pinChanged)
        assertFalse(vaultDisabled)
        assertFalse(biometricDisabled)
        assertFalse(vaultUnlocked)
    }

    @Test
    fun `authenticated actions execute exactly once`() {
        var count = 0
        val executed = VaultAuthGate.runIfAuthenticated(true) { count++ }
        assertTrue(executed)
        assertEquals(1, count)
    }

    @Test
    fun `all background, screen-off, route-exit, and manual lock events lock vault`() {
        VaultLockEvent.entries.forEach { event ->
            assertTrue("Expected $event to lock vault", VaultAuthGate.shouldLockOnEvent(event))
        }
    }

    @Test
    fun `private vault URI detection catches internal vault files`() {
        assertTrue(VaultAuthGate.isPrivateVaultUri("file:///data/user/0/com.redplay.player/files/private_vault/v_123.mp4"))
        assertTrue(VaultAuthGate.isPrivateVaultUri("/data/user/0/com.redplay.player/files/PRIVATE_VAULT/clip.mkv"))
        assertTrue(VaultAuthGate.isPrivateVaultUri("file:///app/private_vault"))
        assertFalse(VaultAuthGate.isPrivateVaultUri("content://media/external/video/media/42"))
        assertFalse(VaultAuthGate.isPrivateVaultUri(null))
        assertFalse(VaultAuthGate.isPrivateVaultUri(""))
    }

    @Test
    fun `public library filter excludes vaulted items and hidden source URIs`() {
        val publicVideo = video(
            uri = "content://media/external/video/media/10",
            vaulted = false,
        )
        val hiddenDuplicate = video(
            uri = "content://media/external/video/media/20",
            vaulted = false,
        )
        val vaultedCopy = video(
            uri = "file:///data/user/0/com.redplay.player/files/private_vault/v_20.mp4",
            vaulted = true,
        )
        val unflaggedPrivatePath = video(
            uri = "file:///data/user/0/com.redplay.player/files/private_vault/v_99.mp4",
            vaulted = false,
        )

        val result = VaultAuthGate.filterPublicVideos(
            videos = listOf(publicVideo, hiddenDuplicate, vaultedCopy, unflaggedPrivatePath),
            hiddenSourceUris = setOf("content://media/external/video/media/20"),
        )

        assertEquals(listOf(publicVideo), result)
    }

    private fun video(uri: String, vaulted: Boolean): VideoItem = VideoItem(
        id = uri,
        contentUri = uri,
        title = "Sample",
        fileName = "Sample.mp4",
        folderName = "Movies",
        bucketId = "movies",
        folderPath = "/Movies",
        durationMs = 60_000L,
        sizeBytes = 10_000L,
        width = 1920,
        height = 1080,
        mimeType = "video/mp4",
        dateAddedSec = 1L,
        dateModifiedSec = 1L,
        isVaulted = vaulted,
    )
}
