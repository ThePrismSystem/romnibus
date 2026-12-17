---
# romnibus-rudv
title: Find why the Kotlin Gradle plugins sometimes fail to resolve in CI
status: todo
type: bug
priority: normal
created_at: 2026-12-17T06:41:06Z
updated_at: 2026-12-17T07:19:57Z
parent: romnibus-pyuu
---

Three CI jobs on 2026-12-17 failed in their first 25 seconds with "Plugin [id: 'org.jetbrains.kotlin.jvm' (or org.jetbrains.kotlin.plugin.serialization), version: '2.4.21'] was not found" in Google, MavenRepo and the Gradle Plugin Portal: PR #3 android-build, PR #5 CodeQL java-kotlin, PR #7 android-test. Gradle reported the plugin as missing, not an HTTP error. The POMs return 200 from Maven Central and the plugin portal, the same restored cache works in the other jobs of each run, every rerun passed, and every run on main passed.

- [x] Add a step that runs only when a Gradle step fails and logs what each repository returned for the plugin marker (`./gradlew help --info --refresh-dependencies`, filtered to the marker and status codes)
- [ ] From the next failure's log, fix the cause (repository order, a mirror, or the cache restore)

A fourth failure, PR #8 android-instrumented on 2026-12-17, could not find ru.vyarus.animalsniffer 2.0.1, so it isn't limited to the Kotlin plugins. Every Android job and the CodeQL build now log what each repository answers for the plugin markers when they fail.
