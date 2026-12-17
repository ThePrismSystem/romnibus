---
# romnibus-im7g
title: Keep DAT imports from stalling the job journal
status: completed
type: task
priority: normal
created_at: 2026-12-17T10:33:04Z
updated_at: 2026-12-17T13:17:26Z
parent: romnibus-1owa
---

DatStore.import replaces a DAT in one transaction, so a failed import keeps the old version. For a MAME-sized DAT (about 300,000 ROMs) that transaction holds romnibus.db's write lock for about 30 s on a desktop SSD and likely minutes on a handheld, and the job journal's writes wait behind it. Most of the time goes into random inserts on the text hash indexes.

Options measured in the Task 5 review of the identification plan: storing crc32 as INTEGER and md5/sha1 as BLOB (about 25% faster, 27% smaller), a larger page cache during the import (about 40% faster), or staging the import in chunks and swapping versions in one short transaction at the end (which also makes the import resumable). Pick one when the data pack plan decides how imports run as jobs.

Task 3 of docs/superpowers/plans/2026-12-17-data-packs.md: staged imports in chunks with one short swap transaction, which also makes them resumable.

## Summary of Changes

Imports now stage: a DAT is written to a STAGING row 500 games per transaction, with the count of committed games kept beside it, and swapped in as the one ACTIVE DAT of its name in one short transaction at the end. Lookups read only ACTIVE DATs, so they keep answering from the previous version during an import. Importing the same bytes after a kill skips the games already committed. Retired versions are swept 5,000 rows per statement. DatStore.import takes the bytes' SHA-256 and an optional name that replaces the header's; DatInfo carries the SHA-256.
