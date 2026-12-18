---
# romnibus-csvs
title: Install Retool's data from a pack
status: completed
type: task
priority: normal
created_at: 2026-12-18T14:44:41Z
updated_at: 2026-12-18T15:03:51Z
parent: romnibus-lzkk
---

Plan: docs/superpowers/plans/2026-12-17-1g1r-engine.md, Task 3.

A data pack install also installs Retool's clone lists, metadata, edition tables and license as files the app keeps, resumable like the DAT imports, and the app reads them without ever failing on a bad one.

- [x] Tests for the install step, pending files, the installer, kill and restart, and reading the files
- [x] curation_file table, CurationFiles, InstallCurationStep and CurationData
- [x] Pack check and prompt list each platform once and Retool's edition rules
- [x] Checks pass, including instrumented

## Summary of Changes

A data pack install now also installs Retool's files. Each clone list, metadata file, config and license is downloaded, then an `install_curation` step decompresses it to `curation-<sha256>.json` in the packs folder, checks its hash, records it in the new `curation_file` table and deletes any installed file no row names. A kill at any point resumes cleanly. The pack check wants the config and license always, and a clone list or metadata file when a library platform's Retool name names it. `CurationData` reads the installed files once per version and turns a file that is missing or doesn't parse into a problem line, never an error. The pack prompt lists each platform once by its display name, then a row for Retool's edition rules when they changed.
