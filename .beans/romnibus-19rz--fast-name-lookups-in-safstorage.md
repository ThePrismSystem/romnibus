---
# romnibus-19rz
title: Fast name lookups in SafStorage
status: draft
type: task
priority: normal
created_at: 2026-12-17T03:33:40Z
updated_at: 2026-12-17T23:32:26Z
parent: romnibus-yaej
---

SafStorage looks a name up by listing the whole directory, and a copy or rename step does about six such lookups. In a folder of several thousand ROMs that grows with the square of the folder size, which could take hours for one set.

Options: build the child document id from the parent's for providers whose ids are paths (ExternalStorageProvider's `primary:Roms/snes/x.zip`) and query that one document, or cache a directory's listing for the length of a step. Either must keep the checks for names taken in another case and for incomplete listings.

Found in the Foundation review of Task 8.
