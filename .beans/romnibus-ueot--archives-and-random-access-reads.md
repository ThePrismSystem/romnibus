---
# romnibus-ueot
title: Archives and random-access reads
status: completed
type: task
priority: normal
created_at: 2026-12-17T08:12:24Z
updated_at: 2026-12-17T10:27:48Z
parent: romnibus-o3dc
blocked_by:
    - romnibus-eevf
---

`Storage.openChannel` on both backends and `FileHasher` for raw files, zip (any method, CP437 names) and 7z, with Commons Compress, XZ and zstd-jni (AAR in the app). Plan: docs/superpowers/plans/2026-12-17-identification.md, Task 3.

## Summary of Changes

`Storage.openChannel` gives random-access reads on every backend: `Files.newByteChannel` for paths and the file descriptor's channel for SAF documents. `FileHasher` hashes a raw file, or each entry of a zip or 7z, into a `HashedFile`. Zip names without the UTF-8 flag read as CP437, and zstd and bzip2 entries are read. Commons Compress, XZ and zstd-jni are new dependencies. The app takes zstd-jni's AAR, which carries the native libraries, and the release build minifies with no new keep rules.

Review fixes: 7z CRC32s come from the archive header when no bytes are needed, so no decoder is built, and decoders get at most half the heap, so a 1.5 GiB dictionary is an error instead of an out-of-memory crash. A hand-written solid 7z fixture stores CRCs where SevenZFile reads them.
