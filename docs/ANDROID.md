# Android app
Doc ULI-AND-001 | Rev A | 2026-12-21 | Author: Rohit Kumar Rathore (RohitRathore.uavision@gmail.com)

Build and install: see APK_BUILD_GUIDE.md. **Not yet compiled.**

Device checks: import `testdata/test.BIN` in airplane mode; cancel a large import; open each tab; tap a timeline event; delete a flight.

## Limitations
- Storage is app-private files (one folder per SHA-256), not Room; not separately encrypted.
- Import runs in a ViewModel coroutine, not WorkManager: it can stop if Android kills the app.
- Graphs are thinned (min/max per bucket); zoom does not reload full-rate data.
- Not implemented: vehicle profiles, reports, settings, DI framework, timed diagnostic events.
- ERR codes are shown as numbers, without interpretation.

## Review notes (Rev B)
Fixed from review: dashboard items overlapped (missing Column); JSON-null vehicle showed "null"; warnings had stray quotes; `modes.json` now read through importlib.resources (the Chaquopy-supported API); leftover incoming folder cleaned at start; free-space check; `import` renamed.
Full-resolution data: the stored BIN is never altered; `app_api.full_series()` re-decodes any window at full rate (tested). UI zoom does not call it yet.
Local encryption (recommended, not implemented): Room + SQLCipher with a random key wrapped by an Android Keystore AES-GCM key; BIN copies in Tink streaming AEAD (decrypt to cache only while decoding, then wipe). Verify current library versions first. Android file-based encryption already protects app-private files on a locked device.
Room migration: entities Flight(sha256 PK, name, vehicle, firmware, size, importedAt), AnalysisRun(flightId, engine/ruleset versions, resultPath), ParameterSnapshot(flightId, name, value); DAO + Flow for the dashboard; keep result.json as a file reference. Add a one-time import of existing folders.
