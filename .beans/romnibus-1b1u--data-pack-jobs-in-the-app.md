---
# romnibus-1b1u
title: Data pack jobs in the app
status: completed
type: task
priority: normal
created_at: 2026-12-17T12:13:34Z
updated_at: 2026-12-17T14:33:18Z
parent: romnibus-1owa
blocked_by:
    - romnibus-vz1u
---

Task 8 of docs/superpowers/plans/2026-12-17-data-packs.md. The INTERNET permission, pack steps wired into the app's job engine, and DataPackUpdates for the library UI to call.

- [x] Instrumented test against MockWebServer
- [x] Permission, wiring, DataPackUpdates, debug network config

## Summary of Changes

The app has the INTERNET permission and one database shared by the journal and a DatStore. Its job engine runs file and data pack steps through RoutingSteps, with downloads in noBackupFilesDir/packs. DataPackUpdates.check asks DataPackSource for the newest pack and returns PackCheck.UpToDate or Available with the DATs the library's folders want, in ES-DE or RomM names; the logic is DataPacks.check in core. install queues a data-pack job and starts the job service. Debug builds allow cleartext to 127.0.0.1 and localhost for the instrumented test, which installs a pack from MockWebServer on the romnibus-thor emulator. Nothing calls these at startup yet; Plan 4's UI will.
