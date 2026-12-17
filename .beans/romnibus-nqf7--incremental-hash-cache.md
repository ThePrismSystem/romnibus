---
# romnibus-nqf7
title: Incremental hash cache
status: todo
type: feature
priority: normal
created_at: 2026-12-17T01:16:34Z
updated_at: 2026-12-17T15:00:09Z
parent: romnibus-714e
---

Never re-read an unchanged file. Keyed by file identity, size and modification time plus the content hash, so a moved file keeps its entry. Resumes per platform after a kill.
