---
# romnibus-f74h
title: Keep instrumented test reports when CI fails
status: completed
type: task
created_at: 2026-12-17T18:11:23Z
updated_at: 2026-12-17T18:11:23Z
---

The android-instrumented job's Gradle log doesn't name failing device tests, which left a failure on PR #50 impossible to diagnose.

- [x] Upload the connected test reports and results as an artifact when the job fails

## Summary of Changes

The android-instrumented job uploads its connected test reports and XML results, kept for 14 days, whenever it fails.
