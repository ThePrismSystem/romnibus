---
# romnibus-22pq
title: Fail a path root's scan while all-files access is off
status: todo
type: task
created_at: 2026-12-17T23:56:10Z
updated_at: 2026-12-17T23:56:10Z
parent: romnibus-37lo
---

With all-files access turned off in Android's settings, a scan of a folder added through the folder browser sees only the files scoped storage still shows, so it drops every other game in that folder from the library. The files stay on disk, and a scan after access comes back restores the rows, at the cost of hashing them again.

The scan step should fail for such a folder instead, with an error saying all-files access is off, so nothing is pruned. Found in the review of the app shell plan's Task 9.

- [ ] Fail a path root's scan step while all-files access is off
- [ ] Say so in the step's error
