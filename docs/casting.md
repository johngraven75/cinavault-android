# Casting: DLNA (and the Chromecast surface)

Implements review finding F15 (DLNA) on top of current main (post PR #30,
Windows v2.1.7 Beta 7 parity). The DLNA implementation is ported from the
earlier PR #32 branch and rebased onto current main; #32's Chromecast
load-path wrapper (`CastPlayer`) is **not** part of this change and stays
with #32 — the Google Cast SDK surface already on main (CastContext,
media-route button, live session listener) is unchanged here.

## What was built

### DLNA / UPnP (new)

- `cast/dlna/DlnaProtocol.kt` (pure, JVM-testable): SSDP M-SEARCH +
  response parsing, device-description parsing (AVTransport service,
  relative control-URL resolution), DIDL-Lite metadata, SOAP envelopes for
  SetAVTransportURI / Play / Pause / Stop / Seek / GetPositionInfo,
  `H:MM:SS` helpers.
- `cast/dlna/LanHttp.kt`: minimal HTTP/1.1 over a raw socket, **LAN-only**.
  See "Why a raw socket" below.
- `cast/dlna/DlnaDiscovery.kt`: holds a `WifiManager.MulticastLock` for the
  scan only, sends three M-SEARCH bursts to 239.255.255.250:1900, fetches
  each description, returns renderers exposing AVTransport, deduped by USN.
  All I/O runs on `Dispatchers.IO`.
- `cast/dlna/DlnaController.kt`: SOAP POST play / pause / stop / seek /
  position. Non-200 responses and SOAP faults are failures carrying the
  renderer's status, never silent.
- `cast/CastMedia.kt` (pure, JVM-testable): MIME mapping from container
  extension / codec / media type — MKV → `video/x-matroska`, WebM →
  `video/webm`, HLS → `application/x-mpegURL`, DASH →
  `application/dash+xml`. The DLNA path uses it for the DIDL-Lite
  `protocolInfo` and media class; it replaces the hardcoded `video/mp4`
  a renderer could reject.
- `ui/ControlScreens.kt` (`CastingScreen`): "Find DLNA renderers" in the
  Casting Center, per-renderer "Cast here", and Pause / Stop for the
  active renderer. `ui/CinaVaultApp.kt` passes the selected title's
  absolute stream URL in.
- `CastingTest.kt`: 20 unit tests (MIME table, customData escaping, SSDP,
  description parsing incl. XXE rejection, SOAP bodies, H:MM:SS, DIDL-Lite
  media class, LanHttp loopback round-trip + non-LAN refusal + chunked
  parsing + 1 MiB response cap).

## Library choice: manual SSDP + SOAP, no new dependency

Owner's decision: manual SSDP + SOAP, no new dependency. Cling / jUPnP is
unmaintained since 2016, pulls a large dependency tree for one AVTransport
use, and its Android support is stale. The two operations CinaVault needs —
M-SEARCH discovery and AVTransport control — are ~200 lines of focused
stdlib code: auditable, no Gradle dependency for CI to resolve, no
unmaintained code in the app. If DLNA later needs browsing
(ContentDirectory) or events, revisit then.

## Why a raw socket for DLNA HTTP

The app forbids cleartext globally (`usesCleartextTraffic=false`, network
security config `cleartextTrafficPermitted="false"`), and DLNA/UPnP control
is plain HTTP on the LAN by specification — no renderer offers HTTPS SOAP.
Weakening the global config would open internet cleartext, so instead
`LanHttp` speaks HTTP over a raw socket and only ever to a private
LAN/loopback host (`DlnaProtocol.isPrivateLanHost`, enforced before
connecting; an SSDP response pointing at an internet host is refused).
Renderer responses are capped at 1 MiB (`MAX_RESPONSE_BYTES`): device
descriptions and SOAP replies are a few kilobytes, and an unbounded read
would let a broken or hostile LAN device exhaust the app's memory.
The stream URL itself stays HTTPS — only renderer-control traffic on the
local network is plain HTTP, which is what UPnP requires. The global
cleartext ban for URL-based traffic is untouched. Device descriptions come
from arbitrary LAN devices, so the XML parser is hardened against XXE
(DOCTYPE disallowed, external entities/DTD off). Note: Sonar rule S5332
flags the `http://` inside those XML feature-name literals — a false
positive (they are parser identifiers, not URLs), marked `NOSONAR` with a
comment in `DlnaProtocol.kt`.

## Auth (F2) — the part that still needs the server

DLNA renderers fetch the stream URL themselves, so the phone's
`Authorization` header never reaches them, and the token is **never** put
in the URL query string (standing rule: "token never in a URL"). Until the
server issues **short-lived signed cast URLs**, an authenticated stream
will be refused by the renderer; discovery, transport, MIME, and result
handling are real and complete, a refused load is reported in the UI
instead of failing silently, and the Casting Center says this on screen.

## Verification

- `python3 scripts/verify_project.py` — passes on this tree; the script
  also asserts the new casting files' invariants.
- `CastingTest` — 20 unit tests, run by CI (`testDebugUnitTest`).
- No Gradle file changes: `build.gradle.kts` files gain no new
  `implementation` lines (stdlib/JDK + the already-present coroutines
  dependency only).
- No kotlinc/Gradle in the authoring sandbox, so the compile + lint gate
  is CI on the PR (`lintDebug` + `testDebugUnitTest` + `assembleDebug`).

## Still needs a device (cannot be proven by CI)

- A real DLNA renderer (smart TV / speaker / receiver) on the same Wi-Fi:
  discovery listing, Play/Pause/Stop, seek/position.
- Multicast on the user's network: some routers/APs block or isolate
  SSDP multicast — if no renderer appears, that is the first thing to check.
