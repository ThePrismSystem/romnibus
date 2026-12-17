---
# romnibus-8zdp
title: CHD headers
status: completed
type: task
priority: normal
created_at: 2026-12-17T08:12:25Z
updated_at: 2026-12-17T11:59:38Z
parent: romnibus-h134
blocked_by:
    - romnibus-i98c
---

CHD v3, v4 and v5 header reading; CHD files identified by their raw SHA-1. Plan: docs/superpowers/plans/2026-12-17-identification.md, Task 10.

## Summary of Changes

`ChdHeaders` reads version 3, 4 and 5 CHD headers (big-endian, offsets from MAME's chd.cpp): logical size, raw SHA-1, combined SHA-1 and parent SHA-1, with an all-zero parent read as none. `FileHasher` hashes a .chd from its header alone, as one entry with the logical size and raw SHA-1, and a file named .chd that isn't one gets an error. A hash hit for a CHD is never exact content, and the arcade matcher skips CHDs.

DVD and hard disk CHDs match their image by hash; CD CHDs store frames with subcode, so they fall back to their name until romnibus-tn00.
