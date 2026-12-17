---
# romnibus-gka9
title: Scaffold the base standard
status: completed
type: task
priority: normal
created_at: 2026-12-17T01:16:33Z
updated_at: 2026-12-17T01:42:37Z
parent: romnibus-pyuu
---

Bring in new-repo-templating's base and shell addon, add CLAUDE.md, then apply the repository settings and install the Renovate and Codecov apps. Plan: docs/superpowers/plans/2026-12-16-foundation.md, Task 1.

## Summary of Changes

Scaffolded new-repo-templating's base into the repository: the lint, links, CodeQL and Scorecard workflows, Renovate, the repository manifest, the issue and PR templates and `scripts/check-base.sh`. Added `CLAUDE.md` (committed, unlike the template's default), ignored Gradle output and console key and seed files, stopped ignoring `*.patch` for the native tools, added the Kotlin `.editorconfig` section, capped Kotlin below 2.4.30 for CodeQL, and taught typos about bean ids and libretro's `metadat` folder. Applying the settings and connecting the apps moved to its own bean, romnibus-xwjv.
