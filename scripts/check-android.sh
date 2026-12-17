#!/usr/bin/env bash
# The Android and Kotlin checks. Each job in .github/workflows/android.yml runs one step;
# run `all` locally before pushing, and `instrumented` with the romnibus-thor emulator or the
# Thor attached. Needs JDK 17 and the Android SDK (ANDROID_HOME); Gradle comes from the
# wrapper at the repository root.

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

usage() {
  cat <<USAGE
Usage: $0 <step>

Steps:
  lint          ktlint, detekt, core's Java API use against minSdk, and Android Lint,
                failing on any warning
  test          Saved database schemas, unit tests for core and app, then Kover failing
                under 80% of lines
  instrumented  Instrumented tests on the attached device or emulator
  build         Debug and release (minified) APKs
  all           lint, test and build (instrumented needs a device, so it runs alone)
USAGE
}

gradle() {
  "$ROOT_DIR/gradlew" -p "$ROOT_DIR" "$@"
}

require_device() {
  if ! adb get-state >/dev/null 2>&1; then
    echo "No device or emulator attached. Start the romnibus-thor emulator or connect the Thor." >&2
    exit 1
  fi
}

step_lint() {
  gradle ktlintCheck detekt :core:animalsnifferMain :app:lintDebug
}

step_test() {
  gradle :core:verifySqlDelightMigration :core:test :core:koverVerify :core:koverXmlReport \
    :tools:test :tools:koverVerify :tools:koverXmlReport \
    :app:testDebugUnitTest :app:koverVerifyDebug :app:koverXmlReportDebug
}

step_instrumented() {
  require_device
  gradle :app:connectedDebugAndroidTest
}

step_build() {
  gradle :app:assembleDebug :app:assembleRelease
}

main() {
  set -euo pipefail
  local step="${1:-}"
  case "$step" in
    lint | test | instrumented | build)
      "step_$step"
      ;;
    all)
      local name
      for name in lint test build; do
        echo "-- $name"
        "step_$name"
      done
      ;;
    -h | --help)
      usage
      ;;
    *)
      usage >&2
      exit 2
      ;;
  esac
}

if [[ "${BASH_SOURCE[0]}" == "${0}" ]]; then
  main "$@"
fi
