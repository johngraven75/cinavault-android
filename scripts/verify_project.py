#!/usr/bin/env python3
from pathlib import Path
import json
import sys

ROOT = Path(__file__).resolve().parents[1]
errors: list[str] = []


def read(path: str) -> str:
    target = ROOT / path
    if not target.is_file():
        errors.append(f"missing file: {path}")
        return ""
    return target.read_text(encoding="utf-8").replace("\r\n", "\n")


def require(path: str, *tokens: str) -> str:
    text = read(path)
    for token in tokens:
        if token not in text:
            errors.append(f"missing invariant in {path}: {token}")
    return text


gradle = require(
    "app/build.gradle.kts",
    "versionCode = 2107",
    'versionName = "2.1.7"',
    'buildConfigField("String", "CINAVAULT_BUILD", "\\\"v2.1.7-beta-7\\\"")',
    "compileSdk = 36",
    "targetSdk = 36",
    "minSdk = 24",
    "play-services-cast-framework:22.3.1",
    "media3-exoplayer:1.10.1",
)

require(
    "app/src/main/AndroidManifest.xml",
    'android:usesCleartextTraffic="false"',
    'android:networkSecurityConfig="@xml/network_security_config"',
    'android:allowBackup="false"',
    "CinaVaultCastOptionsProvider",
    "CinaVaultPlaybackService",
)
require("app/src/main/res/xml/network_security_config.xml", 'cleartextTrafficPermitted="false"')
require(
    "app/src/main/java/com/cinavault/android/security/SecureSessionStore.kt",
    "AndroidKeyStore",
    "AES/GCM/NoPadding",
    "setRandomizedEncryptionRequired(true)",
)
require(
    "app/src/main/java/com/cinavault/android/network/CinaVaultApi.kt",
    'require(url.protocol.equals("https"',
    '"/api/library"',
    '"/api/auth/password"',
    '"/api/auth/access-key"',
    '"/api/control/snapshot"',
    '"/api/control/action"',
    '"/api/agent/status"',
    '"/api/agent/chat"',
    '"/api/agent/face"',
    "HttpsURLConnection",
    "instanceFollowRedirects = false",
)
require(
    "app/src/main/java/com/cinavault/android/ui/AgentPanel.kt",
    "drawBitmapMesh",
    "rememberReduceMotion",
    "PortraitMath.pose",
)
require(
    "app/src/main/java/com/cinavault/android/ui/LibraryScreen.kt",
    "GridCells.Adaptive",
    "RemoteArtwork",
    "AI-MANAGED LIBRARY",
)
require(
    "app/src/main/java/com/cinavault/android/ui/PlayerScreen.kt",
    "DefaultHttpDataSource.Factory",
    "CastContext",
    "MediaLoadRequestData",
)
require("app/src/main/AndroidManifest.xml", "CHANGE_WIFI_MULTICAST_STATE")
require(
    "app/src/main/java/com/cinavault/android/cast/CastMedia.kt",
    "mimeTypeFor",
    "castCustomDataJson",
    "video/x-matroska",
)
require(
    "app/src/main/java/com/cinavault/android/cast/dlna/DlnaProtocol.kt",
    "AVTransport",
    "parseDeviceDescription",
    "setAvTransportUri",
    "disallow-doctype-decl",
    "audioItem",
)
require(
    "app/src/main/java/com/cinavault/android/cast/dlna/DlnaDiscovery.kt",
    "MulticastLock",
    "ssdpSearchRequest",
)
require(
    "app/src/main/java/com/cinavault/android/cast/dlna/DlnaController.kt",
    "SOAPAction",
    "positionSeconds",
)
require(
    "app/src/main/java/com/cinavault/android/cast/dlna/LanHttp.kt",
    "isPrivateLanHost",
    "Refusing LAN HTTP",
    "MAX_RESPONSE_BYTES",
)
require(
    "app/src/main/java/com/cinavault/android/ui/ControlScreens.kt",
    "DlnaDiscovery",
    "Find DLNA renderers",
)
require(
    "app/src/test/java/com/cinavault/android/CastingTest.kt",
    "mimeType_prefersContainerExtension",
    "parseDeviceDescription_rejectsDoctypeXxe",
    "lanHttp_refusesNonLanHostsWithoutConnecting",
)

require(
    "app/src/main/java/com/cinavault/android/CinaVaultViewModel.kt",
    "SecureSessionStore",
    "smartSort",
    "runAutopilotNow",
    "loadControlSnapshot",
    "runControlAction",
)

contract_text = read("docs/platform-parity.json")
if contract_text:
    try:
        contract = json.loads(contract_text)
    except json.JSONDecodeError as exc:
        errors.append(f"invalid docs/platform-parity.json: {exc}")
    else:
        expected_repositories = [
            "johngraven75/CinaVault-Premium",
            "johngraven75/cinavault-android",
            "johngraven75/Cinavault-Server-Premium-Edition-iOS",
        ]
        if contract.get("includedRepositories") != expected_repositories:
            errors.append("platform contract included repository set drifted")
        reference = contract.get("reference", {})
        expected_reference = {
            "repository": "johngraven75/CinaVault-Premium",
            "release": "v2.1.7-beta-7",
            "displayName": "v2.1.7 Beta 7 Build 219",
            "semanticVersion": "2.1.7",
            "platform": "windows",
        }
        if reference != expected_reference:
            errors.append("Android parity contract must exactly reference Windows v2.1.7 Beta 7 Build 219")
        beta7 = contract.get("windowsBeta7", {})
        if beta7.get("release") != "v2.1.7-beta-7" or beta7.get("referenceMain") != "2a7638dd":
            errors.append("Android parity contract must record the Windows v2.1.7-beta-7 reference (main 2a7638dd)")
        if "standingRule" not in contract:
            errors.append("Android parity contract must record the 2026-11-02 all-platform standing rule")
        if not beta7.get("leftBehind"):
            errors.append("Android parity contract must explicitly list Windows changes left behind on Android")
        policy = contract.get("changePolicy", {})
        for key in ("fullFileReplacementsOnly", "noRegressions", "crossPlatformAuditRequired"):
            if policy.get(key) is not True:
                errors.append(f"platform policy must keep {key}=true")

require(
    "app/src/main/java/com/cinavault/android/data/WindowsBeta7Parity.kt",
    "v2.1.7-beta-7",
    "2a7638dd",
    "vault-encryption",
    "wireguard-vpn",
    "google-drive",
    "phase7-skin-themes",
    "tailscale-connectivity",
    "LEFT BEHIND",
)
require(
    "app/src/main/java/com/cinavault/android/data/TailnetEndpoint.kt",
    "100.64.0.0/10",
    "TAILNET_HTTP",
    "isUsableEndpoint",
)
release = require(
    ".github/workflows/release.yml",
    "ANDROID_KEYSTORE_BASE64",
    "ANDROID_KEYSTORE_PASSWORD",
    "ANDROID_KEY_ALIAS",
    "ANDROID_KEY_PASSWORD",
    "Require stable release signing identity",
    "apksigner",
)
if "keytool -genkeypair" in release or "ephemeral-automation" in release:
    errors.append("release workflow must not generate an ephemeral signing identity")

if errors:
    print("CinaVault Android v2.1.7-beta-7 parity verification failed:")
    for error in errors:
        print(f" - {error}")
    sys.exit(1)

print("CinaVault Android v2.1.7-beta-7 parity verification passed.")
