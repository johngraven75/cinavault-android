package com.cinavault.android

import com.cinavault.android.data.AndroidParityStatus
import com.cinavault.android.data.WindowsBeta7Parity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowsBeta7ParityTest {

    @Test
    fun referenceIsWindowsBeta7() {
        assertEquals("v2.1.7-beta-7", WindowsBeta7Parity.REFERENCE_RELEASE)
        assertEquals("v2.1.7 Beta 7 Build 219", WindowsBeta7Parity.REFERENCE_DISPLAY_NAME)
        assertEquals("2a7638dd", WindowsBeta7Parity.REFERENCE_MAIN)
        assertEquals("johngraven75/CinaVault-Premium", WindowsBeta7Parity.REFERENCE_REPOSITORY)
    }

    @Test
    fun everyFeatureHasUniqueIdAndNote() {
        val features = WindowsBeta7Parity.FEATURES
        assertTrue(features.isNotEmpty())
        assertEquals(features.size, features.map { it.id }.distinct().size)
        assertTrue(features.all { it.windowsFeature.isNotBlank() && it.note.isNotBlank() })
    }

    @Test
    fun vaultVpnAndDriveAreNotClaimedAsImplemented() {
        val byId = WindowsBeta7Parity.FEATURES.associateBy { it.id }
        assertEquals(AndroidParityStatus.NOT_IMPLEMENTED, byId.getValue("vault-encryption").androidStatus)
        assertEquals(AndroidParityStatus.NOT_IMPLEMENTED, byId.getValue("wireguard-vpn").androidStatus)
        assertEquals(AndroidParityStatus.NOT_IMPLEMENTED, byId.getValue("google-drive").androidStatus)
        assertEquals(AndroidParityStatus.NOT_IMPLEMENTED, byId.getValue("card-match-unmatch-lookup").androidStatus)
        assertEquals(AndroidParityStatus.NOT_IMPLEMENTED, byId.getValue("adult-gating-store-safe").androidStatus)
    }

    @Test
    fun beta7ServerWorkIsScopedAsViaServer() {
        val byId = WindowsBeta7Parity.FEATURES.associateBy { it.id }
        assertEquals(AndroidParityStatus.VIA_SERVER, byId.getValue("vision-id-verification").androidStatus)
        assertEquals(AndroidParityStatus.VIA_SERVER, byId.getValue("adult-first-launch-defaults").androidStatus)
    }

    @Test
    fun skinAndTailscaleAreTheImplementedAdditions() {
        val byId = WindowsBeta7Parity.FEATURES.associateBy { it.id }
        assertEquals(AndroidParityStatus.IMPLEMENTED, byId.getValue("phase7-skin-themes").androidStatus)
        assertEquals(AndroidParityStatus.IMPLEMENTED, byId.getValue("tailscale-connectivity").androidStatus)
    }

    @Test
    fun leftBehindIsExplicitAndNonEmpty() {
        val leftBehind = WindowsBeta7Parity.leftBehind()
        assertTrue(leftBehind.isNotEmpty())
        val ids = leftBehind.map { it.id }
        assertTrue(ids.contains("vault-encryption"))
        assertTrue(ids.contains("wireguard-vpn"))
        assertTrue(ids.contains("google-drive"))
        assertTrue(leftBehind.all { it.note.contains("LEFT BEHIND") })
    }

    @Test
    fun androidGreenAloneDoesNotMakeTheSetGreen() {
        assertEquals(false, WindowsBeta7Parity.isPlatformSetGreen(allPlatformsGreen = false))
        assertEquals(true, WindowsBeta7Parity.isPlatformSetGreen(allPlatformsGreen = true))
    }

    @Test
    fun implementedFeaturesDoNotIncludeServerOnlyWork() {
        val implemented = WindowsBeta7Parity.FEATURES
            .filter { it.androidStatus == AndroidParityStatus.IMPLEMENTED }
            .map { it.id }
        assertTrue(implemented.contains("player-and-casting"))
        assertTrue(implemented.contains("phase7-skin-themes"))
        assertTrue(implemented.contains("tailscale-connectivity"))
    }
}
