package com.cinavault.android.data

/**
 * Honest status of the Android remote client against Windows
 * CinaVault-Premium v2.1.7-beta-7 (main 2a7638dd), "v2.1.7 Beta 7
 * Build 219".
 *
 * This is scaffolding for parity work, not a claim of duplication:
 * a feature marked NOT_IMPLEMENTED is genuinely absent on Android,
 * VIA_SERVER means the Windows server does the work and Android only
 * displays or triggers it through the authenticated remote API, and
 * PLATFORM_LIMITATION means the Windows capability is represented by
 * an equivalent remote control instead of running locally on Android.
 *
 * Standing rule (2026-11-02): every Windows change carries over to ALL
 * OS versions on every new build. Android being green on its own does
 * NOT make the platform set green; the set is green only when every
 * platform is checked and passing through publish and release.
 *
 * This file replaces WindowsBeta3Parity (the beta-3 pairing) in full.
 */
enum class AndroidParityStatus {
    IMPLEMENTED,
    VIA_SERVER,
    NOT_IMPLEMENTED,
    PLATFORM_LIMITATION,
}

data class WindowsBeta7Feature(
    val id: String,
    val windowsFeature: String,
    val androidStatus: AndroidParityStatus,
    val note: String,
)

object WindowsBeta7Parity {
    const val REFERENCE_RELEASE: String = "v2.1.7-beta-7"
    const val REFERENCE_DISPLAY_NAME: String = "v2.1.7 Beta 7 Build 219"
    const val REFERENCE_MAIN: String = "2a7638dd"
    const val REFERENCE_REPOSITORY: String = "johngraven75/CinaVault-Premium"

    const val STANDING_RULE: String =
        "Every Windows change carries over to ALL OS versions on every new " +
            "build, nothing left behind unless the owner specifically says " +
            "otherwise for that change. Nothing counts as green until ALL OS " +
            "versions are greenlit through publish and release."

    val FEATURES: List<WindowsBeta7Feature> = listOf(
        WindowsBeta7Feature(
            id = "library-remote-browsing",
            windowsFeature = "Library browsing with authenticated artwork and streaming",
            androidStatus = AndroidParityStatus.VIA_SERVER,
            note = "Android browses the server library over HTTPS with opaque " +
                "media keys and authenticated artwork and byte-range streams; " +
                "it does not own the library database.",
        ),
        WindowsBeta7Feature(
            id = "player-and-casting",
            windowsFeature = "Media playback and casting",
            androidStatus = AndroidParityStatus.IMPLEMENTED,
            note = "Media3 ExoPlayer playback with a background media session " +
                "service and Google Cast discovery and playback handoff.",
        ),
        WindowsBeta7Feature(
            id = "metadata-and-poster-refresh",
            windowsFeature = "Metadata and poster refresh on media cards",
            androidStatus = AndroidParityStatus.VIA_SERVER,
            note = "Enrichment runs on the Windows server; Android refreshes " +
                "visible cards through stable media-key reconciliation. " +
                "There is no local enrichment engine on Android.",
        ),
        WindowsBeta7Feature(
            id = "vision-id-verification",
            windowsFeature = "Vision ID poster and metadata verification with automatic autopilot (Beta 7)",
            androidStatus = AndroidParityStatus.VIA_SERVER,
            note = "Verification and the autopilot run on the server. Android " +
                "only displays the verified state the server reports for " +
                "each item; it runs no vision model locally.",
        ),
        WindowsBeta7Feature(
            id = "card-match-unmatch-lookup",
            windowsFeature = "3-dot card menu: Match, Unmatch, Lookup",
            androidStatus = AndroidParityStatus.NOT_IMPLEMENTED,
            note = "LEFT BEHIND: no card dropdown menu exists in the Android " +
                "codebase, so Match, Unmatch and Lookup cannot be run from " +
                "an Android media card. Windows offers them in CardCornerMenu.",
        ),
        WindowsBeta7Feature(
            id = "background-ai-enrichment",
            windowsFeature = "Background AI enrichment and AI Autopilot",
            androidStatus = AndroidParityStatus.VIA_SERVER,
            note = "Enrichment and autopilot run on the server; Android shows " +
                "the agent panel and runs a server action only when the " +
                "control snapshot reports it as enabled.",
        ),
        WindowsBeta7Feature(
            id = "adult-poster-metadata-automation",
            windowsFeature = "Adult poster and metadata automation",
            androidStatus = AndroidParityStatus.NOT_IMPLEMENTED,
            note = "LEFT BEHIND: adult provider asset files are bundled but " +
                "no Android code references them to run local automation; " +
                "any automation today is server-side only.",
        ),
        WindowsBeta7Feature(
            id = "adult-first-launch-defaults",
            windowsFeature = "First-launch adult metadata defaults: ThePornDB and StashDB only (Beta 7)",
            androidStatus = AndroidParityStatus.VIA_SERVER,
            note = "The default is a property of the Windows server's first " +
                "launch, so a fresh server paired with this client already " +
                "carries it. Android itself has no provider setup flow.",
        ),
        WindowsBeta7Feature(
            id = "vault-encryption",
            windowsFeature = "App vault encryption: passphrase, XChaCha20-Poly1305, Argon2id",
            androidStatus = AndroidParityStatus.NOT_IMPLEMENTED,
            note = "LEFT BEHIND: no passphrase gate, XChaCha20-Poly1305 or " +
                "Argon2id exists on Android. SecureSessionStore is " +
                "AndroidKeyStore AES-GCM session storage only and is not " +
                "a vault; it must not be described as vault encryption. " +
                "The Beta 6 vault-unlock freeze fix is a Windows-internal " +
                "change with no Android counterpart.",
        ),
        WindowsBeta7Feature(
            id = "wireguard-vpn",
            windowsFeature = "WireGuard VPN install and profiles",
            androidStatus = AndroidParityStatus.NOT_IMPLEMENTED,
            note = "LEFT BEHIND: no WireGuard code, profile store or VPN " +
                "service exists on Android. This is the Windows server's " +
                "own VPN feature; the separate Tailscale connection path " +
                "below is the phone-side tunnel and does not replace it.",
        ),
        WindowsBeta7Feature(
            id = "google-drive",
            windowsFeature = "Google Drive OAuth and listing",
            androidStatus = AndroidParityStatus.NOT_IMPLEMENTED,
            note = "LEFT BEHIND: no Google Drive OAuth or listing code " +
                "exists on Android. On Windows, Drive listing and " +
                "ingestion remain a follow-up even after the OAuth work.",
        ),
        WindowsBeta7Feature(
            id = "adult-gating-store-safe",
            windowsFeature = "Adult-provider gating and store-safe mode",
            androidStatus = AndroidParityStatus.NOT_IMPLEMENTED,
            note = "LEFT BEHIND: Android has no store-safe edition gate. " +
                "Its shared contract requires every metadata provider to " +
                "remain enabled, and bundled adult provider assets are " +
                "marked enabled with no gate found in Android code.",
        ),
        WindowsBeta7Feature(
            id = "redesign-shell-and-home",
            windowsFeature = "Six-phase redesign: plain-language shell, streaming Home, one design system (Beta 7)",
            androidStatus = AndroidParityStatus.PLATFORM_LIMITATION,
            note = "The redesign is a Windows-frontend change. Android " +
                "implements the same visual contract in its own native " +
                "Compose shell (plain-language destinations, discovery " +
                "home, larger poster cards); there is no shared frontend " +
                "code to port. The Phase 7 skin below is the part of the " +
                "new look that does carry over.",
        ),
        WindowsBeta7Feature(
            id = "phase7-skin-themes",
            windowsFeature = "Phase 7 skin: Aurum Noir default, Neon Dynasty and Aurora Royale selectable",
            androidStatus = AndroidParityStatus.IMPLEMENTED,
            note = "Ported in this build: the three Phase 7 palettes are " +
                "Compose skins in CinaVaultTheme.kt, Aurum Noir is the " +
                "default, the other two are selectable in Settings and " +
                "persisted, and the deep-rounded shape language ships " +
                "with them. Screens that still reference the legacy " +
                "default-skin tokens directly are a recorded follow-on; " +
                "the skin is not claimed pixel-identical to Windows.",
        ),
        WindowsBeta7Feature(
            id = "tailscale-connectivity",
            windowsFeature = "Tailscale connection path to the server (owner-directed Android addition, 2026-12-25)",
            androidStatus = AndroidParityStatus.IMPLEMENTED,
            note = "Implemented in this build, scoped honestly: the app " +
                "accepts the server's tailnet address (100.64.0.0/10 or " +
                "a MagicDNS *.ts.net name) as a first-class endpoint and " +
                "connects while the phone's own Tailscale VPN is up. " +
                "The app does NOT embed a tunnel: there is no tsnet " +
                "runtime in this codebase, and plain http is accepted " +
                "only for tailnet hosts, never for the public internet.",
        ),
        WindowsBeta7Feature(
            id = "server-core-local",
            windowsFeature = "Local server core runtime",
            androidStatus = AndroidParityStatus.PLATFORM_LIMITATION,
            note = "Android is a remote client by design and does not run " +
                "the Windows server runtime. Server administration is " +
                "represented by authenticated control snapshot and action " +
                "views, which show an action only when the server " +
                "confirms support.",
        ),
        WindowsBeta7Feature(
            id = "other-destinations-remote-controls",
            windowsFeature = "Downloads, Live TV, Security, Cloud and NAS, Extensions, Settings destinations",
            androidStatus = AndroidParityStatus.VIA_SERVER,
            note = "These destinations exist as generic server control " +
                "screens on Android, not as local implementations of the " +
                "Windows tabs.",
        ),
    )

    /** Windows changes in this reference that Android has not yet ported. */
    fun leftBehind(): List<WindowsBeta7Feature> =
        FEATURES.filter { it.androidStatus == AndroidParityStatus.NOT_IMPLEMENTED }

    /**
     * The platform set is green only when every platform is green.
     * An Android-only green result must never be reported as set-green.
     */
    fun isPlatformSetGreen(allPlatformsGreen: Boolean): Boolean = allPlatformsGreen
}
