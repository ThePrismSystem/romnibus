---
# romnibus-h134
title: CHD header identification
status: completed
type: feature
priority: normal
created_at: 2026-12-17T01:16:34Z
updated_at: 2026-12-18T05:07:15Z
parent: romnibus-5zua
---

Read the original SHA-1 from a CHD header without decompressing.

## Summary of Changes

CHD headers are read without decompressing (romnibus-8zdp), and a CHD whose header SHA-1 matches a DAT entry is identified by hash. CD CHDs store frames with subcode, so their header SHA-1 matches no Redump track; hashing them as Redump does moved to Formats as romnibus-tn00, under CHD for CD systems.
