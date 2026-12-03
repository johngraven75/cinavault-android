# Casting: Chromecast + DLNA

Branch `casting/dlna-chromecast` (from main `a6b262b`). Implements review
findings F15 (DLNA) and F2 (cast auth, client side), and hardens the
Chromecast handoff. Builds on PR #31's F16 (live Cast session listener) and
F10 (deferred Cast init) patterns — the session listener is re-implemented
here so this branch stands alone on main; when #31 merges first, the
identical listener code will conflict trivially on `ControlScreens.kt`.

## What was built

### Chromecast (Google Cast SDK, already integrated)

- `cast/CastMedia.kt` (pure, JVM-testable): MIME mapping from container
  extension / codec / media type — MKV → `video/x-matroska`, WebM →
  `video/webm`, HLS → `application/x-mpegURL`, DASH →
  `application/dash+xml`, etc. Replaces the hardcoded `video/mp4` that a
  receiver could reject. Also builds the `customData` JSON that offers the
  bearer token to the receiver (see Auth below).
- `cast/CastPlayer.kt`: thin Play Services wrapper. Loads the media on the
  connected receiver with the correct MIME, title/subtitle/poster metadata,
  and `customData`; checks the load result and reports success/failure to
  the caller on the main thread instead of toasting "Casting …"
  unconditionally. Nothing here touches `CastContext` until the user casts,
  preserving the deferred init from F10.
- `ui/PlayerScreen.kt`: "Cast now" now goes through `CastPlayer` and pauses
  the local ExoPlayer when the receiver accepts the load.
- `ui/ControlScreens.kt` (`CastingScreen`): live `SessionManagerListener`
  (F16 pattern) so the connected-device name updates without a manual
  refresh, plus a "Cast now" button for the selected title.
- `ui/CinaVaultApp.kt`: `CastingScreen` now receives the absolute stream
  URL and the session token.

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
- `cast/dlna/DlnaController.kt`: SOAP POST play / pause / stop / seek /
  position. Non-200 and SOAP faults are failures with the renderer's status,
  never silent.
- `ui/ControlScreens.kt`: "Find DLNA renderers" in the Casting Center,
  per-renderer "Cast here", and Pause / Stop for the active renderer.
- `CastingTest.kt`: 20 unit tests (MIME table, customData escaping, SSDP,
  description parsing incl. XXE rejection, SOAP bodies, H:MM:SS, DIDL-Lite
  media class, LanHttp loopback round-trip + non-LAN refusal + chunked
  parsing + 1 MiB response cap).

## Library choice: manual SSDP + SOAP, no new dependency

Cling (and its jUPnP fork) is unmaintained since 2016, pulls a large
dependency tree for a single AVTransport use, and its Android support is
stale. The two operations CinaVault needs — M-SEARCH discovery and
AVTransport control — are ~200 lines of focused stdlib code, auditable,
with no Gradle dependency for CI to resolve and no unmaintained code in the
app. If DLNA later needs browsing (ContentDirectory) or events, revisit
then; do not add Cling for playback alone.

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

Both Chromecast and DLNA renderers fetch the stream URL themselves, so the
phone's `Authorization` header never reaches them. What this branch does
client-side:

- Chromecast: the bearer token is offered in the load request's
  `customData` (`{"cinavault":{"authorization":"Bearer <token>"}}`) for a
  CinaVault-aware receiver to use.
- The token is **never** put in the URL query string (standing rule:
  "token never in a URL").

What is still missing, and is a server decision (not guessed here):

- The stock receiver (`CC1AD845`) ignores `customData`, and DLNA
  renderers have no customData channel at all, so an authenticated stream
  still gets a 401 on the receiver until the server issues **short-lived
  signed cast URLs** (preferred — works for both Cast and DLNA, and for
  Windows/iOS too) or ships a custom Cast receiver that reads the token
  from `customData`. Until then, discovery, transport, MIME, and result
  handling are real and complete, and a refused load is reported in the UI
  instead of failing silently. The Casting Center says this on screen.

## Verification

- `python3 scripts/verify_project.py` — must pass (exit 0); the script now
  also asserts the new casting files' invariants.
- `CastingTest` — 20 unit tests, run by CI (`testDebugUnitTest`).
- Brace/paren balance checked on every changed file before pushing.
- No kotlinc/java in this sandbox and Gradle does not run here, so the
  compile + lint gate is CI on the PR (`lintDebug` + `testDebugUnitTest` +
  `assembleDebug`).

## Still needs a device / emulator (cannot be proven by CI)

- Chromecast: real receiver, signed cast URL once the server provides it
  (or a public stream to prove the handoff end-to-end today).
- DLNA: a real renderer (smart TV / speaker / receiver) on the same Wi-Fi:
  discovery listing, Play/Pause/Stop, and seek/position.
- Multicast on the user's network: some routers/APs block or isolate
  SSDP multicast — if no renderer appears, that is the first thing to check.
