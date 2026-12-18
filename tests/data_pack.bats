#!/usr/bin/env bats

setup() {
  SCRIPT="$BATS_TEST_DIRNAME/../scripts/data-pack.sh"
  BIN="$BATS_TEST_TMPDIR/bin"
  OUT="$BATS_TEST_TMPDIR/out"
  mkdir -p "$BIN" "$OUT"
  export GH_LOG="$BATS_TEST_TMPDIR/gh.log"
  export GIT_LOG="$BATS_TEST_TMPDIR/git.log"
  export RELEASES_JSON='[]' TAKEN='' PREVIOUS_MANIFEST=''
  # gh answers from RELEASES_JSON through the caller's own --jq filter, serves
  # PREVIOUS_MANIFEST as any release's manifest.json, and knows the tags in TAKEN.
  cat >"$BIN/gh" <<'STUB'
#!/usr/bin/env bash
printf '%s\n' "$*" >>"$GH_LOG"
case "$1 $2" in
  "release list")
    while [[ $# -gt 0 && "$1" != "--jq" ]]; do shift; done
    jq -r "$2" <<<"$RELEASES_JSON"
    ;;
  "release download")
    while [[ $# -gt 0 && "$1" != "--dir" ]]; do shift; done
    cp "$PREVIOUS_MANIFEST" "$2/manifest.json"
    ;;
  "release view")
    [[ " $TAKEN " == *" $3 "* ]]
    ;;
esac
STUB
  cat >"$BIN/git" <<'STUB'
#!/usr/bin/env bash
printf '%s\n' "$*" >>"$GIT_LOG"
if [[ "$*" == *"rev-parse HEAD"* ]]; then
  echo cfa993720857619c41e117863462e857fa3db9a9
fi
STUB
  chmod +x "$BIN/gh" "$BIN/git"
  export PATH="$BIN:$PATH"
}

# Writes a manifest of the given version whose files have the given content hashes.
manifest() {
  local version="$1"
  shift
  jq -n --arg version "$version" '{format: 1, version: $version, sources: [], files: ($ARGS.positional
    | map({kind: "dat", asset: (. + ".dat.xz"), name: ., source: "libretro-database", path: ".",
      size: 1, sha256: ., content_sha256: ., games: 1}))}' --args "$@"
}

release() {
  jq -n --arg tag "$1" --argjson draft "${2:-false}" '{tagName: $tag, isDraft: $draft, isPrerelease: false}'
}

@test "changed is true when no data pack has been released" {
  RELEASES_JSON="[$(release v0.1.0)]"
  manifest 2026.12.21 a b >"$OUT/manifest.json"
  run "$SCRIPT" changed "$OUT"
  [ "$status" -eq 0 ]
}

@test "changed is true when a hash differs from the newest published pack" {
  RELEASES_JSON="[$(release data-2026.12.20 true), $(release v0.2.0), $(release data-2026.12.14)]"
  PREVIOUS_MANIFEST="$BATS_TEST_TMPDIR/previous.json"
  manifest 2026.12.14 a b >"$PREVIOUS_MANIFEST"
  manifest 2026.12.21 a c >"$OUT/manifest.json"
  run "$SCRIPT" changed "$OUT"
  [ "$status" -eq 0 ]
  grep -q '^release download data-2026.12.14 ' "$GH_LOG"
}

@test "changed is false when the hashes match in another order" {
  RELEASES_JSON="[$(release data-2026.12.14)]"
  PREVIOUS_MANIFEST="$BATS_TEST_TMPDIR/previous.json"
  manifest 2026.12.14 b a >"$PREVIOUS_MANIFEST"
  manifest 2026.12.21 a b >"$OUT/manifest.json"
  run "$SCRIPT" changed "$OUT"
  [ "$status" -eq 1 ]
}

@test "release takes the date tag when it's free and never marks it latest" {
  manifest 2026.12.21 a >"$OUT/manifest.json"
  touch "$OUT/a.dat.xz"
  run "$SCRIPT" release "$OUT" cfa9937 6a8adb9
  [ "$status" -eq 0 ]
  grep -q '^release create data-2026.12.21 --latest=false --title Data pack 2026.12.21 ' "$GH_LOG"
  grep -q "$OUT/a.dat.xz" "$GH_LOG"
  grep -q "$OUT/manifest.json" "$GH_LOG"
}

@test "release adds a counter when the tag is taken" {
  TAKEN="data-2026.12.21"
  manifest 2026.12.21 a >"$OUT/manifest.json"
  run "$SCRIPT" release "$OUT" cfa9937 6a8adb9
  [ "$status" -eq 0 ]
  grep -q '^release create data-2026.12.21.2 ' "$GH_LOG"
}

@test "release counts past every taken tag" {
  TAKEN="data-2026.12.21 data-2026.12.21.2"
  manifest 2026.12.21 a >"$OUT/manifest.json"
  run "$SCRIPT" release "$OUT" cfa9937 6a8adb9
  [ "$status" -eq 0 ]
  grep -q '^release create data-2026.12.21.3 ' "$GH_LOG"
}

@test "release notes credit libretro-database and its license" {
  manifest 2026.12.21 a >"$OUT/manifest.json"
  run "$SCRIPT" release "$OUT" cfa993720857619c41e117863462e857fa3db9a9 6a8adb9aaa1fdb64a42e8a77f3c869265b47c004
  [ "$status" -eq 0 ]
  grep -q 'libretro-database' "$GH_LOG"
  grep -q 'CC BY-SA 4.0' "$GH_LOG"
  grep -q 'cfa993720857619c41e117863462e857fa3db9a9' "$GH_LOG"
}

@test "release notes credit retool-clonelists-metadata and its license" {
  manifest 2026.12.21 a >"$OUT/manifest.json"
  run "$SCRIPT" release "$OUT" cfa993720857619c41e117863462e857fa3db9a9 6a8adb9aaa1fdb64a42e8a77f3c869265b47c004
  [ "$status" -eq 0 ]
  grep -q 'retool-clonelists-metadata' "$GH_LOG"
  grep -q 'BSD-3-Clause' "$GH_LOG"
  grep -q '6a8adb9aaa1fdb64a42e8a77f3c869265b47c004' "$GH_LOG"
}

@test "fetch clones only the DAT folders and prints the commit" {
  run "$SCRIPT" fetch "$BATS_TEST_TMPDIR/libretro"
  [ "$status" -eq 0 ]
  [ "$output" = "cfa993720857619c41e117863462e857fa3db9a9" ]
  grep -q -- '--depth 1 --filter=blob:none --sparse' "$GIT_LOG"
  grep -q 'sparse-checkout set metadat/no-intro metadat/redump metadat/mame metadat/fbneo-split' "$GIT_LOG"
}

@test "fetch-retool clones Retool's data folders and prints the commit" {
  RETOOL_URL="$BATS_TEST_TMPDIR/retool.git" run "$SCRIPT" fetch-retool "$BATS_TEST_TMPDIR/retool"
  [ "$status" -eq 0 ]
  [ "$output" = "cfa993720857619c41e117863462e857fa3db9a9" ]
  grep -q -- "--depth 1 --filter=blob:none --sparse $BATS_TEST_TMPDIR/retool.git" "$GIT_LOG"
  grep -q 'sparse-checkout set clonelists metadata config' "$GIT_LOG"
}

@test "fetch-retool clones unexpectedpanda's repository by default" {
  run "$SCRIPT" fetch-retool "$BATS_TEST_TMPDIR/retool"
  [ "$status" -eq 0 ]
  grep -q 'https://github.com/unexpectedpanda/retool-clonelists-metadata.git' "$GIT_LOG"
}

@test "an unknown step prints usage and exits 2" {
  run "$SCRIPT" nonsense
  [ "$status" -eq 2 ]
  [[ "$output" == *"Usage:"* ]]
}

@test "a step without its arguments prints usage and exits 2" {
  run "$SCRIPT" release "$OUT" cfa9937
  [ "$status" -eq 2 ]
  [[ "$output" == *"Usage:"* ]]
}
