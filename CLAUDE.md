# CLAUDE.md

Romnibus is a ROM collection manager for Android handhelds, built first for the AYN Thor's
two screens and usable on one. It identifies ROMs against DATs, keeps one copy per game by
the user's 1G1R rules, filters and ranks games by scores and curated lists, compresses and
converts formats, and decrypts 3DS games with keys the user imports. Every file operation
is previewed first and resumes after Android kills the app. The repository is public under
GPLv3.

The design is in `docs/superpowers/specs/2026-12-16-romnibus-design.md`; read it before
changing how files are identified, grouped, changed or resumed. The feature research
behind it is in `docs/research/2026-12-16-feature-research.md`.

## Status

Scaffolded from `new-repo-templating`'s base. The parts land plan by plan; the plans are
in `docs/superpowers/plans/`. Update this file whenever the layout or a check changes.

| Path       | What                                                        | Stack                   |
| ---------- | ----------------------------------------------------------- | ----------------------- |
| `core/`    | Domain logic with no Android dependency, for both apps      | Kotlin/JVM              |
| `app/`     | The Android app                                             | Kotlin, Jetpack Compose |
| `tools/`   | Build-time tools run in CI, such as the data pack builder   | Kotlin/JVM              |
| `docs/`    | Design, research and implementation plans                   | Markdown                |
| `.beans/`  | Work tracking: milestones, epics, features and tasks        | beans                   |
| `scripts/` | Check scripts, one step per CI job; `tests/` holds their bats tests | Bash            |

The Gradle build lives at the repository root, so `core`, `app` and `tools` (and later `desktop`)
are sibling modules. `core` applies only the Kotlin JVM plugin and must never see the Android SDK.
`tools` runs only on the JVM in CI, so the Android API limit doesn't apply to it.

Each check script has one step per CI job, and `all` runs every step:

| Script                     | Steps (CI job is `<part>-<step>`)                                          |
| -------------------------- | -------------------------------------------------------------------------- |
| `scripts/check-base.sh`    | `gitleaks`, `zizmor`, `actionlint`, `typos`, `markdownlint`, `commits`     |
| `scripts/check-shell.sh`   | `lint` (shellcheck, shfmt), `test` (bats)                                  |
| `scripts/check-android.sh` | `lint`, `test`, `instrumented`, `build`                                    |

`scripts/data-pack.sh` isn't a check: `.github/workflows/data-pack.yml` runs its `fetch`,
`fetch-retool`, `changed` and `release` steps every Monday to publish a data pack, a
`data-YYYY.MM.DD` release built by `:tools:run` from libretro-database's DATs and Retool's
clone lists, metadata and edition tables. A manual run of the workflow only builds the pack
unless `publish` is set.

The Android steps need JDK 17 and `ANDROID_HOME`; Gradle comes from the wrapper. `all` in
`check-android.sh` leaves out `instrumented`, which needs a device or emulator attached.
A new required check goes in `.github/repo-standards.json`, then `apply-settings.sh` from
new-repo-templating applies it.

## Storage

Every file operation goes through `Storage` in `core`. `PathStorage` works on file system
paths, for folders reached with all-files access and later for the desktop app. `SafStorage` in
`app` works on document URIs, for folders the user grants through the system picker.
`RoutingStorage` sends `content://` refs to `SafStorage` and paths to `PathStorage`. Both
backends pass the contract tests in `core/src/testFixtures` (`StorageContract`): `PathStorage`
on the JVM and `SafStorage` on the device, against `TestDocumentsProvider`. That's a debug-only
documents provider with two roots that acts like ExternalStorageProvider on casefolded storage or
a FAT card: a name is taken whatever its case, a taken name becomes `name (1)`, and characters
FAT can't hold become `_`. It's enabled only while the test runs.

## Emulator

Instrumented tests need two displays, like the Thor. The `romnibus-thor` emulator has a
1920x1080 top screen at 320 dpi and a 1240x1080 second display. Create it once:

```bash
echo no | "$ANDROID_HOME/cmdline-tools/latest/bin/avdmanager" create avd -n romnibus-thor \
  -k "system-images;android-33;google_apis;x86_64"
```

Then set these in `~/.android/avd/romnibus-thor.avd/config.ini`: `hw.lcd.width=1920`,
`hw.lcd.height=1080`, `hw.lcd.density=320`, `hw.ramSize=4096`, and for the second display
`hw.display1.width=1240`, `hw.display1.height=1080`, `hw.display1.density=320`,
`hw.display1.flag=1739`, `hw.display1.xOffset=0` and `hw.display1.yOffset=1080`.

Start it headless on a free port and point adb at it:

```bash
"$ANDROID_HOME/emulator/emulator" -avd romnibus-thor -no-window -no-audio -no-snapshot \
  -gpu swiftshader_indirect -port 5610
ANDROID_SERIAL=emulator-5610 scripts/check-android.sh instrumented
```

`ANDROID_SERIAL` keeps Gradle off any other attached device. If the second display is missing,
`adb emu multidisplay add 1 1240 1080 320 1739` adds it. CI starts the same emulator in the
`android-instrumented` job.

## Work tracking

Work is tracked in beans (`.beans/`), never in ad hoc todo lists. Each task in a plan has
a bean. Mark it in progress when you start, check off its items as they land, and complete
it with a summary of changes. Commit bean files with the work they describe.
`beans list --ready` shows what can start now.

## Rules

- Tests come first: write the failing test, watch it fail, then write the code.
- `@Suppress` on a lint, ktlint or detekt rule isn't allowed. Fix the code, or change the
  shared config with a comment giving the reason.
- Kover fails a module under 80% of lines, and Codecov fails a pull request whose changed
  lines are under 90% covered.
- Classes and files marked `@DeviceOnly` are left out of Kover, so each one needs instrumented
  tests. Compose component files and the theme's token classes are marked this way.
- `core` runs on Android from API 29, so it may only use the Java APIs Android 10 has. The
  `lint` step checks this with Animal Sniffer against the gummy-bears API 29 signature.
- Never commit ROMs, BIOS files, console keys or seeds, not even as test fixtures. Tests
  generate their bytes.
- ROM contents never leave the device; only hashes, sizes and names go to metadata
  services. Keys never reach logs or diagnostics.
- Dependencies must be GPLv3-compatible. extract-xiso (four-clause BSD), RPCS3 code
  (GPL-2.0-only) and projects without a license are out.
- All prose in the repository (docs, comments, commit messages, PR descriptions) and all
  UI text goes through the humanizer skill. All visual and interface design goes through
  the impeccable skill.
