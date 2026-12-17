---
# romnibus-nqf7
title: Incremental hash cache
status: completed
type: feature
priority: normal
created_at: 2026-12-17T01:16:34Z
updated_at: 2026-12-17T16:05:48Z
parent: romnibus-714e
---

Never re-read an unchanged file. Keyed by file identity, size and modification time plus the content hash, so a moved file keeps its entry. Resumes per platform after a kill.

## Summary of Changes

Done in the scan step task: a folder scan keeps a file's stored hashes while its size, modification time and hash fingerprint are unchanged, so an unchanged rescan reads nothing. A moved file keeps its row when its file key, size, time and a stored sample of its bytes match. Each platform folder is its own job step, so a killed scan resumes at the folder it was in without hashing again what it had stored.
