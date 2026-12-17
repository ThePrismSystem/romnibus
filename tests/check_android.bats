#!/usr/bin/env bats

setup() {
  SCRIPT="$BATS_TEST_DIRNAME/../scripts/check-android.sh"
}

# Prints the Gradle arguments a step would run, without running Gradle.
gradle_args() {
  # shellcheck source=scripts/check-android.sh
  source "$SCRIPT"
  gradle() { echo "$*"; }
  case "$1" in
    lint) step_lint ;;
    test) step_test ;;
  esac
}

@test "help lists every step and exits 0" {
  run "$SCRIPT" --help
  [ "$status" -eq 0 ]
  [[ "$output" == *"lint"* ]]
  [[ "$output" == *"test"* ]]
  [[ "$output" == *"instrumented"* ]]
  [[ "$output" == *"build"* ]]
}

@test "an unknown step exits 2" {
  run "$SCRIPT" nonsense
  [ "$status" -eq 2 ]
}

@test "instrumented without a device says so and exits 1" {
  mkdir -p "$BATS_TEST_TMPDIR/bin"
  printf '#!/usr/bin/env bash\nexit 1\n' >"$BATS_TEST_TMPDIR/bin/adb"
  chmod +x "$BATS_TEST_TMPDIR/bin/adb"
  PATH="$BATS_TEST_TMPDIR/bin:$PATH" run "$SCRIPT" instrumented
  [ "$status" -eq 1 ]
  [[ "$output" == *"No device or emulator attached"* ]]
}

@test "test also checks the saved database schemas" {
  run gradle_args test
  [ "$status" -eq 0 ]
  [[ "$output" == *":core:verifySqlDelightMigration"* ]]
}

@test "lint checks core against the Android API level" {
  run gradle_args lint
  [ "$status" -eq 0 ]
  [[ "$output" == *":core:animalsnifferMain"* ]]
}

@test "test runs and gates the tools module" {
  run gradle_args test
  [ "$status" -eq 0 ]
  [[ "$output" == *":tools:test"* ]]
  [[ "$output" == *":tools:koverVerify"* ]]
}
