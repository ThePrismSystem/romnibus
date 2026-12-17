---
# romnibus-pyuu
title: Repository standard and CI
status: completed
type: epic
priority: normal
created_at: 2026-12-17T01:16:32Z
updated_at: 2026-12-17T07:37:18Z
parent: romnibus-r827
---

The new-repo-templating standard and the Android checks, all required on every pull request. Design: Quality gates.

## Summary of Changes

The base standard, the Gradle modules with their Android checks, the repository settings and the CI fix for Maven Central rate limits are all in. main requires 15 checks, and Codecov and Renovate run on every pull request.
