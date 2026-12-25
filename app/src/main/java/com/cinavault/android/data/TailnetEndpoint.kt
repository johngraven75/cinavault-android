package com.cinavault.android.data

import java.net.URI
import java.util.Locale

/**
 * Tailscale connection path for the Android client (owner-directed,
 * 2026-12-25).
 *
 * Honest scope: this app does NOT embed a Tailscale tunnel. There is
 * no tsnet/Go runtime in this Kotlin codebase, and adding one is a
 * separate project (gomobile toolchain, a second node identity to
 * provision, and a rewrite of this client's HTTP plumbing). Instead,
 * the phone's own Tailscale app provides the tunnel — the handset is
 * already a tailnet node — and CinaVault treats the tailnet as a
 * network path: the user enters the server's tailnet address and the
 * app connects to it like any other endpoint while the Tailscale VPN
 * is up.
 *
 * What this file does is the safety-critical part: it decides which
 * endpoint strings the login screen may accept.
 *  - https:// is accepted for any host (relay or MagicDNS alike).
 *  - http:// is accepted ONLY for tailnet hosts — a 100.64.0.0/10
 *    address or a *.ts.net MagicDNS name — because that traffic rides
 *    inside the WireGuard tunnel. Plain http:// to the public internet
 *    stays rejected, exactly as before this feature.
 *  - Anything else is invalid.
 *
 * The matching platform rule lives in res/xml/network_security_config.xml:
 * cleartext stays forbidden globally and is permitted only for ts.net
 * domains. Raw 100.x http is therefore still blocked by the platform
 * unless the server is reached by its MagicDNS name; the recommended
 * server setup is Tailscale Serve, which gives the MagicDNS name a
 * real HTTPS certificate and needs no cleartext at all.
 */
enum class CinaVaultConnectionKind {
    /** https:// to any host — the pre-existing encrypted relay path. */
    RELAY_HTTPS,

    /** https:// to a tailnet host (MagicDNS name or 100.64.0.0/10). */
    TAILNET_HTTPS,

    /** http:// to a tailnet host; encrypted by the WireGuard tunnel. */
    TAILNET_HTTP,

    /** Not acceptable as a CinaVault server endpoint. */
    INVALID,
}

object TailnetEndpoint {

    /** True when [host] is a Tailscale address: *.ts.net or 100.64.0.0/10. */
    fun isTailnetHost(host: String): Boolean {
        val normalized = host.trim().lowercase(Locale.ROOT).trimEnd('.')
        if (normalized.endsWith(".ts.net")) return true
        return isTailnetIpv4(normalized)
    }

    /** Tailscale assigns IPv4 addresses from the CGNAT range 100.64.0.0/10. */
    fun isTailnetIpv4(host: String): Boolean {
        val parts = host.split(".")
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        return octets[0] == 100 && octets[1] in 64..127
    }

    /** The host of an endpoint string, or null when it does not parse. */
    fun hostOf(raw: String): String? = runCatching {
        URI(raw.trim()).host
    }.getOrNull()

    /** Classify an endpoint string the user typed. */
    fun classify(raw: String): CinaVaultConnectionKind {
        val uri = runCatching { URI(raw.trim()) }.getOrNull() ?: return CinaVaultConnectionKind.INVALID
        val host = uri.host ?: return CinaVaultConnectionKind.INVALID
        val tailnet = isTailnetHost(host)
        return when (uri.scheme?.lowercase(Locale.ROOT)) {
            "https" -> if (tailnet) CinaVaultConnectionKind.TAILNET_HTTPS else CinaVaultConnectionKind.RELAY_HTTPS
            "http" -> if (tailnet) CinaVaultConnectionKind.TAILNET_HTTP else CinaVaultConnectionKind.INVALID
            else -> CinaVaultConnectionKind.INVALID
        }
    }

    /** The login button's gate: replaces the old https://-only prefix check. */
    fun isUsableEndpoint(raw: String): Boolean =
        classify(raw) != CinaVaultConnectionKind.INVALID

    /** True when connecting needs the phone's Tailscale VPN to be up. */
    fun requiresTailscaleVpn(raw: String): Boolean = when (classify(raw)) {
        CinaVaultConnectionKind.TAILNET_HTTPS, CinaVaultConnectionKind.TAILNET_HTTP -> true
        else -> false
    }
}
