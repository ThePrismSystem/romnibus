---
# romnibus-jzg5
title: Gradle modules and Android checks
status: completed
type: task
priority: normal
created_at: 2026-12-17T01:16:33Z
updated_at: 2026-12-17T01:52:59Z
parent: romnibus-pyuu
blocked_by:
    - romnibus-gka9
    - romnibus-xwjv
---

The `core` and `app` modules with streaming SHA-1 as the first code, ktlint, detekt, Android Lint, Kover at 80% per module, `scripts/check-android.sh` and the android workflow. Plan: docs/superpowers/plans/2026-12-16-foundation.md, Task 2.

## Summary of Changes

The Gradle build at the repository root with `core` (Kotlin/JVM, streaming SHA-1 as its first code) and `app` (Compose stand-in `MainActivity`, `@DeviceOnly`). ktlint, detekt with zero issues, Android Lint with warnings as errors, and Kover at 80% per module. `scripts/check-android.sh` (lint, test, instrumented, build) with bats tests, the shell addon, the android workflow with per-module Codecov uploads, CodeQL for Kotlin, and the new required checks in the manifest. Backups are off on every Android version. The launcher icon is deferred to the Design milestone (romnibus-mzgh), with a commented lint exception until it lands.
