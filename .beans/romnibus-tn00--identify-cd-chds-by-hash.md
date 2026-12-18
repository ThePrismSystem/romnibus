---
# romnibus-tn00
title: Identify CD CHDs by hash
status: draft
type: task
priority: normal
created_at: 2026-12-17T11:57:23Z
updated_at: 2026-12-18T05:07:15Z
parent: romnibus-i9e0
---

A CD CHD (chdman createcd) stores 2448-byte frames, the 2352-byte sectors plus 96 bytes of subcode, with tracks padded to whole frames, so the raw SHA-1 in its header matches no Redump track. PS1, Saturn, Sega CD, PC Engine CD, Dreamcast and 3DO CHDs, and NetherSX2's PS2 CHDs, fall back to name matching.

Options: record the Redump game when Romnibus converts a disc to CHD, keyed by the header's SHA-1, so its own conversions stay verified; or decode the CHD's hunks (libchdr is BSD-3-Clause) and hash each track as Redump does. MAME disk CHDs in arcade sets match by the header's combined SHA-1 instead, which FileHasher doesn't keep yet.
