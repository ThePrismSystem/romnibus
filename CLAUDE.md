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
| `docs/`    | Design, research and implementation plans                   | Markdown                |
| `.beans/`  | Work tracking: milestones, epics, features and tasks        | beans                   |
| `scripts/` | Check scripts, one step per CI job; `tests/` holds their bats tests | Bash            |

The Gradle build lives at the repository root, so `core` and `app` (and later `desktop`) are
sibling modules. `core` applies only the Kotlin JVM plugin and must never see the Android SDK.

Each check script has one step per CI job, and `all` runs every step:

| Script                     | Steps (CI job is `<part>-<step>`)                                          |
| -------------------------- | -------------------------------------------------------------------------- |
| `scripts/check-base.sh`    | `gitleaks`, `zizmor`, `actionlint`, `typos`, `markdownlint`, `commits`     |
| `scripts/check-shell.sh`   | `lint` (shellcheck, shfmt), `test` (bats)                                  |
| `scripts/check-android.sh` | `lint`, `test`, `instrumented`, `build`                                    |

The Android steps need JDK 17 and `ANDROID_HOME`; Gradle comes from the wrapper. `all` in
`check-android.sh` leaves out `instrumented`, which needs a device or emulator attached.
A new required check goes in `.github/repo-standards.json`, then `apply-settings.sh` from
new-repo-templating applies it.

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
- Classes marked `@DeviceOnly` are left out of Kover, so each one needs instrumented tests.
- Never commit ROMs, BIOS files, console keys or seeds, not even as test fixtures. Tests
  generate their bytes.
- ROM contents never leave the device; only hashes, sizes and names go to metadata
  services. Keys never reach logs or diagnostics.
- Dependencies must be GPLv3-compatible. extract-xiso (four-clause BSD), RPCS3 code
  (GPL-2.0-only) and projects without a license are out.
- All prose in the repository (docs, comments, commit messages, PR descriptions) and all
  UI text goes through the humanizer skill. All visual and interface design goes through
  the impeccable skill.
