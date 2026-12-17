---
# romnibus-k6c2
title: Wait for the emulator's second display in CI
status: completed
type: bug
created_at: 2026-12-17T19:08:42Z
updated_at: 2026-12-17T19:08:42Z
---

PR #50's first android-instrumented run failed because `adb emu multidisplay add` ran before the emulator's display pipe was up ("MultiDisplayPipe is not up yet", "KO: setMultiDisplay not supported"). The tests that need two displays then ran on one.

- [x] Retry the display add until the emulator accepts it
- [x] Wait until Android reports two displays before the tests run, and fail with a message if it never does

## Summary of Changes

The android-instrumented job retries `adb emu multidisplay add` every 2 seconds for up to 2 minutes, then waits up to a minute for Android to list two displays before running the tests.
