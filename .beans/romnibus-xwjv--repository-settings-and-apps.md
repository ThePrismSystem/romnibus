---
# romnibus-xwjv
title: Repository settings and apps
status: completed
type: task
priority: normal
created_at: 2026-12-17T01:42:37Z
updated_at: 2026-12-17T07:19:53Z
parent: romnibus-pyuu
---

After the scaffold merges: run apply-settings.sh (dry run first), install the Renovate and Codecov GitHub apps, and store Codecov's upload token as the CODECOV_TOKEN secret. Rerun apply-settings.sh whenever the manifest's required checks change. Plan: docs/superpowers/plans/2026-12-16-foundation.md, Task 1, Step 7.

- [x] Run apply-settings.sh (dry run, then applied 2026-12-16)
- [x] Maintainer installs the Renovate app
- [x] Maintainer installs the Codecov app and sets CODECOV_TOKEN
- [x] Rerun apply-settings.sh after Task 2 adds the Android and shell checks

## Summary of Changes

The maintainer installed the Renovate and Codecov apps and set CODECOV_TOKEN. apply-settings.sh ran again on 2026-12-17 once the Foundation pull requests had merged, and the main ruleset now requires 15 checks, among them android-lint, android-test, android-build, android-instrumented, shell-lint, shell-test, analyze (java-kotlin) and codecov/patch.
