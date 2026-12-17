---
# romnibus-eevf
title: Hashes, header rules and N64 byte order
status: completed
type: task
priority: normal
created_at: 2026-12-17T08:12:24Z
updated_at: 2026-12-17T09:06:40Z
parent: romnibus-s6l9
---

`RomHasher` computing CRC32, MD5 and SHA-1 in one streaming pass, with headerless and N64-normalised alt hashes and the Game Boy CGB flag. Plan: docs/superpowers/plans/2026-12-17-identification.md, Task 2.

## Summary of Changes

`MultiHasher` (CRC32, MD5 and SHA-1 in one pass), `HeaderRule` (copier 512, iNES, FWNES, Atari 7800 and Lynx, with No-Intro's presence rules), `N64Order` detection, and `RomHasher`, which hashes a stream through a fixed buffer and adds headerless or `.z64`-order alt hashes and the Game Boy CGB flag. Byte groups that straddle reads carry over; sizes are Long. detekt's MagicNumber now ignores enum constants, with a reason.

Review fixes: the CGB flag, the header decision and the sizes follow the bytes actually read, so a stream shorter than its declared size can't crash the hasher or leave an alt of empty-input hashes; a read of zero bytes no longer ends the hash.
