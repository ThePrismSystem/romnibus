---
# romnibus-ad1z
title: Resumable job queue
status: todo
type: feature
created_at: 2026-12-17T01:16:33Z
updated_at: 2026-12-17T01:16:33Z
parent: romnibus-vi2z
---

Jobs are planned as steps and journaled before any file changes. Each step checks the file system first, writes to a temp name, verifies by hash and renames into place. On launch the engine reconciles the journal before resuming.
