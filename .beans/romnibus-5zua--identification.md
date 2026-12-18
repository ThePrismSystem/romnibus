---
# romnibus-5zua
title: Identification
status: completed
type: epic
priority: normal
created_at: 2026-12-17T01:16:34Z
updated_at: 2026-12-18T05:07:15Z
parent: romnibus-sw7t
---

Port the desktop app's Rust tests for each part first; they are the specification. Design: Features > Library and identification.

## Summary of Changes

Files are identified by hash against No-Intro, Redump and arcade DATs: header rules and N64 byte order, archives, disc sheets hashed as one unit, CHD headers, arcade sets by inner CRCs, misfile detection and the name parser. The DATs come from data packs or the user's own imports.
