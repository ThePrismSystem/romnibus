---
# romnibus-rudv
title: Find why the Kotlin Gradle plugins sometimes fail to resolve in CI
status: completed
type: bug
priority: normal
created_at: 2026-12-17T06:41:06Z
updated_at: 2026-12-17T07:37:11Z
parent: romnibus-pyuu
---

Three CI jobs on 2026-12-17 failed in their first 25 seconds with "Plugin [id: 'org.jetbrains.kotlin.jvm' (or org.jetbrains.kotlin.plugin.serialization), version: '2.4.21'] was not found" in Google, MavenRepo and the Gradle Plugin Portal: PR #3 android-build, PR #5 CodeQL java-kotlin, PR #7 android-test. Gradle reported the plugin as missing, not an HTTP error. The POMs return 200 from Maven Central and the plugin portal, the same restored cache works in the other jobs of each run, every rerun passed, and every run on main passed.

- [x] Add a step that runs only when a Gradle step fails and logs what each repository returned for the plugin marker (`./gradlew help --info --refresh-dependencies`, filtered to the marker and status codes)
- [x] From the next failure's log, fix the cause (repository order, a mirror, or the cache restore)

A fourth failure, PR #8 android-instrumented on 2026-12-17, could not find ru.vyarus.animalsniffer 2.0.1, so it isn't limited to the Kotlin plugins. Every Android job and the CodeQL build now log what each repository answers for the plugin markers when they fail.

## Summary of Changes

The failure-only log caught it on PR #13 and PR #14 (CodeQL, 2026-12-17): Maven Central answered the plugin marker request with HTTP 429 Too Many Requests three times, and Gradle reported the plugin as not found. Gradle retries a 429, but only three times from a 1 second backoff. gradle.properties now sets org.gradle.internal.repository.max.tentatives=6 and org.gradle.internal.repository.initial.backoff=2000, so it waits about a minute in all; against a local server that always answers 429 the build made six requests at 2, 4, 8, 16 and 32 seconds instead of three within 3 seconds. The CodeQL build also reads the Gradle dependency cache now (read-only) instead of fetching everything. The log step stays, so a 429 that outlasts the retries shows up the same way.
