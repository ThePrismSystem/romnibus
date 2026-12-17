---
# romnibus-rudv
title: Find why the Kotlin Gradle plugins sometimes fail to resolve in CI
status: todo
type: bug
created_at: 2026-12-17T06:41:06Z
updated_at: 2026-12-17T06:41:06Z
parent: romnibus-pyuu
---

Three CI jobs on 2026-12-17 failed in their first 25 seconds with "Plugin [id: 'org.jetbrains.kotlin.jvm' (or org.jetbrains.kotlin.plugin.serialization), version: '2.4.21'] was not found" in Google, MavenRepo and the Gradle Plugin Portal: PR #3 android-build, PR #5 CodeQL java-kotlin, PR #7 android-test. Gradle reported the plugin as missing, not an HTTP error. The POMs return 200 from Maven Central and the plugin portal, the same restored cache works in the other jobs of each run, every rerun passed, and every run on main passed.

- [ ] Add a step that runs only when a Gradle step fails and logs what each repository returned for the plugin marker (`./gradlew help --info --refresh-dependencies`, filtered to the marker and status codes)
- [ ] From the next failure's log, fix the cause (repository order, a mirror, or the cache restore)
