---
# romnibus-dsqz
title: Android job service and instrumented CI
status: completed
type: task
priority: normal
created_at: 2026-12-17T01:16:33Z
updated_at: 2026-12-17T03:25:16Z
parent: romnibus-ad1z
blocked_by:
    - romnibus-r3jc
---

The foreground service that runs the queue, its 6-hour timeout handling, and the required instrumented job on a two-display emulator. Plan: docs/superpowers/plans/2026-12-16-foundation.md, Task 7.

## Summary of Changes

`JobRunner` in core runs one pass at a time (reconcile, then the queue until it's empty, then `onIdle`). A start during a pass extends it and replaces its `onIdle`, a stop cancels it, and a start after a stop waits for the stopped pass to end. `RomnibusApp` holds the journal (Android SQLite), engine and runner; `JobService` is a data sync foreground service that runs the runner and stops with `stopSelf(startId)`, and `MainActivity` starts it when work is waiting. Instrumented tests run a queued copy job and reconcile an interrupted one on the two-display `romnibus-thor` emulator, locally and in the new `android-instrumented` CI job. Running core on Android found `Path.of` and `Stream.toList()`, which API 29 lacks; the lint step now checks core against the API 29 signature with Animal Sniffer.

Review fixes: a pass that fails outside a step ends like one that ran out of work (the runner clears itself, `onIdle` stops the service, a later start runs again) and the app logs the error instead of crashing. New instrumented tests cover work resuming when the app opens and the service stopping once the queue is empty.
