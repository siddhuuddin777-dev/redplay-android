package com.redplay.player

import com.redplay.player.core.util.SecurityUtils
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityUtilsTest {

    @Test
    fun hashAndVerifyPin_usesUniqueSaltAndValidatesAccurately() {
        val hash1 = SecurityUtils.hashPin("4829")
        val hash2 = SecurityUtils.hashPin("4829")

        assertNotEquals(hash1, hash2)
        assertTrue(SecurityUtils.verifyPin("4829", hash1))
        assertTrue(SecurityUtils.verifyPin("4829", hash2))
        assertFalse(SecurityUtils.verifyPin("4820", hash1))
        assertFalse(SecurityUtils.verifyPin("4829", null))
        assertFalse(SecurityUtils.verifyPin("4829", "malformed"))
    }
}
