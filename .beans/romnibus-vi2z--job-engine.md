---
# romnibus-vi2z
title: Job engine
status: todo
type: epic
created_at: 2026-12-17T01:16:33Z
updated_at: 2026-12-17T01:16:33Z
parent: romnibus-r827
---

Every long or file-changing action runs as a journaled job whose steps are idempotent, so the app resumes after Android kills it. Design: Architecture > Jobs.
