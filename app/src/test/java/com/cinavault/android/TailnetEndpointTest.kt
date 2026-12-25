package com.cinavault.android

import com.cinavault.android.data.CinaVaultConnectionKind
import com.cinavault.android.data.TailnetEndpoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TailnetEndpointTest {

    @Test
    fun httpsRelayEndpointsStillWork() {
        assertEquals(
            CinaVaultConnectionKind.RELAY_HTTPS,
            TailnetEndpoint.classify("https://relay.example.com"),
        )
        assertTrue(TailnetEndpoint.isUsableEndpoint("https://relay.example.com:8443"))
        assertFalse(TailnetEndpoint.requiresTailscaleVpn("https://relay.example.com"))
    }

    @Test
    fun tailnetHttpsEndpointsAreRecognised() {
        assertEquals(
            CinaVaultConnectionKind.TAILNET_HTTPS,
            TailnetEndpoint.classify("https://desktop.example-tailnet.ts.net"),
        )
        assertTrue(TailnetEndpoint.requiresTailscaleVpn("https://desktop.example-tailnet.ts.net"))
        assertEquals(
            CinaVaultConnectionKind.TAILNET_HTTPS,
            TailnetEndpoint.classify("https://100.100.20.15"),
        )
    }

    @Test
    fun tailnetHttpIsAllowedOnlyInsideTheTunnel() {
        assertEquals(
            CinaVaultConnectionKind.TAILNET_HTTP,
            TailnetEndpoint.classify("http://100.104.10.9:32400"),
        )
        assertEquals(
            CinaVaultConnectionKind.TAILNET_HTTP,
            TailnetEndpoint.classify("http://desktop.example-tailnet.ts.net:8080"),
        )
        assertTrue(TailnetEndpoint.isUsableEndpoint("http://100.64.0.1"))
        assertTrue(TailnetEndpoint.isUsableEndpoint("http://100.127.255.254"))
    }

    @Test
    fun publicHttpStaysRejected() {
        assertEquals(
            CinaVaultConnectionKind.INVALID,
            TailnetEndpoint.classify("http://example.com"),
        )
        assertFalse(TailnetEndpoint.isUsableEndpoint("http://192.168.1.20:8080"))
        assertFalse(TailnetEndpoint.isUsableEndpoint("http://100.128.0.1"))
        assertFalse(TailnetEndpoint.isUsableEndpoint("http://100.63.255.255"))
    }

    @Test
    fun malformedEndpointsAreInvalid() {
        assertEquals(CinaVaultConnectionKind.INVALID, TailnetEndpoint.classify(""))
        assertEquals(CinaVaultConnectionKind.INVALID, TailnetEndpoint.classify("not a url"))
        assertEquals(CinaVaultConnectionKind.INVALID, TailnetEndpoint.classify("ftp://example.com"))
        assertEquals(CinaVaultConnectionKind.INVALID, TailnetEndpoint.classify("https://"))
        assertFalse(TailnetEndpoint.isUsableEndpoint("100.100.20.15"))
    }

    @Test
    fun tailnetHostDetection() {
        assertTrue(TailnetEndpoint.isTailnetHost("machine.tailnet-name.ts.net"))
        assertTrue(TailnetEndpoint.isTailnetHost("100.64.3.4"))
        assertFalse(TailnetEndpoint.isTailnetHost("ts.net"))
        assertFalse(TailnetEndpoint.isTailnetHost("example.com"))
        assertFalse(TailnetEndpoint.isTailnetHost("100.200.1.1"))
        assertFalse(TailnetEndpoint.isTailnetHost("100.64.1"))
    }
}
