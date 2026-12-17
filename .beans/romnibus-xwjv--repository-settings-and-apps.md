---
# romnibus-xwjv
title: Repository settings and apps
status: todo
type: task
priority: normal
created_at: 2026-12-17T01:42:37Z
updated_at: 2026-12-17T01:52:59Z
parent: romnibus-pyuu
---

After the scaffold merges: run apply-settings.sh (dry run first), install the Renovate and Codecov GitHub apps, and store Codecov's upload token as the CODECOV_TOKEN secret. Rerun apply-settings.sh whenever the manifest's required checks change. Plan: docs/superpowers/plans/2026-12-16-foundation.md, Task 1, Step 7.

- [x] Run apply-settings.sh (dry run, then applied 2026-12-16)
- [ ] Maintainer installs the Renovate app
- [ ] Maintainer installs the Codecov app and sets CODECOV_TOKEN
- [ ] Rerun apply-settings.sh after Task 2 adds the Android and shell checks
