---
# romnibus-vz1u
title: Download and install data packs
status: completed
type: task
priority: normal
created_at: 2026-12-17T12:13:33Z
updated_at: 2026-12-17T14:33:18Z
parent: romnibus-1owa
blocked_by:
    - romnibus-01ef
---

Task 7 of docs/superpowers/plans/2026-12-17-data-packs.md. The HTTP client, the GitHub release lookup, download and import job steps, the routing executor and the installer that plans a pack job.

- [x] Http and UrlConnectionHttp
- [x] DataPackSource with rate-limit and error handling
- [x] DownloadStep, ImportDatStep, PackSteps, RoutingSteps
- [x] DataPackInstaller and the kill-and-restart test

## Summary of Changes

Http and UrlConnectionHttp fetch over plain HTTP GET with a generic User-Agent, following redirects; a URL that doesn't parse is an IOException. DataPackSource.latest finds the newest published data- release with a manifest; GitHub's rate limit becomes RateLimitedException with the reset time, and every other failure a DataPackException. DownloadStep writes to a temp file and takes its name only once size and SHA-256 match; ImportDatStep decompresses, imports through the staged DatStore import and deletes the download, and counts as done only when both happened. RoutingSteps sends each step to FileSteps or PackSteps, and DataPackInstaller plans a download and an import per file. A kill-and-restart test kills a two-DAT install at every storage call and database write and checks it finishes cleanly. Deferred review minors are in the data packs plan's ledger and the final summary.
