# CinaVault Android

Android client for CinaVault Premium **v1.0.3 Pre-Beta Build 103**.

This repository follows the same release discipline as the Windows application:

- full-file replacements only; no partial patch hunks;
- no regressions or removal of existing user-facing capabilities;
- pull-request validation before merge;
- automated debug and release APK builds;
- signed release artifacts when signing secrets are configured;
- SHA-256 checksums for published artifacts;
- guarded release publication;
- automated dependency maintenance, stale-work hygiene, artifact cleanup, and failure reporting;
- Android parity with the v2 Build 2 spatial UI, account access, remote library, streaming, casting, and AI-managed media experience.

The Android application will connect to a CinaVault Premium server through its authenticated HTTPS remote endpoint. Local desktop-only server administration features will be represented by remote controls and status views rather than attempting to run the Windows server runtime on Android.

## Downloadable test build

The `Android v1.0.3 Pre-Beta Build 103 Installable TEST APK` workflow publishes a clearly
labeled debug-signed prerelease APK, SHA-256 checksum, and install notes. This TEST
package uses the `.debug` application id so it cannot be confused with or replace
the production-signed app.

## Current status (2026-12-01)

- The app version remains **v1.0.3 Pre-Beta Build 103**
  (`versionName 1.0.3`, `versionCode 1003` in `app/build.gradle.kts`).
- Merged to `main`: the performance pass (PR #31) — artwork caching,
  faster search and sort, player error recovery, and deferred startup
  work.
- In progress: DLNA discovery/playback and Chromecast hardening are
  implemented in open PR #32. Its CI is currently failing and it is not
  merged; casting is therefore not yet part of the build on `main`.
