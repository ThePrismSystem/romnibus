---
# romnibus-9c7i
title: Fix two minors from the Foundation review
status: completed
type: bug
priority: normal
created_at: 2026-12-17T04:49:38Z
updated_at: 2026-12-17T04:49:38Z
parent: romnibus-vi2z
---

Two minors deferred in the Foundation reviews, fixed at the user's request.

- [ ] A step planned with an uppercase SHA-1 never matches, because `FileSteps` compares hashes as written and `Hashing` gives lowercase. DATs may publish either case, so every copy and delete from such a plan would fail.
- [x] Opening the app reads the journal on the main thread (`JobService.startIfWork` from `MainActivity.onStart`), which opens SQLite the first time and can stall the first frame.

## Summary of Changes

`FileSteps` compares hashes ignoring case (`FileStepsTest.aHashInUppercaseMatches`). `MainActivity.onStart` checks the queue in a coroutine that reads the journal on `Dispatchers.IO` and starts the service only while the activity is started (`JobServiceTest.openingTheAppReadsNoDatabaseOnTheMainThread`, which fails on any SQLite read StrictMode sees on the main thread).
