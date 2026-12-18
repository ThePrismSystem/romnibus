#!/usr/bin/env bash
# Builds and publishes the weekly data pack. .github/workflows/data-pack.yml runs
# `fetch` and `fetch-retool`, then the builder, then `changed` and `release`. `changed` and `release`
# need gh signed in, or GH_TOKEN and GH_REPO set.

LIBRETRO_URL="https://github.com/libretro/libretro-database.git"
LIBRETRO_FOLDERS=(metadat/no-intro metadat/redump metadat/mame metadat/fbneo-split)
RETOOL_URL="${RETOOL_URL:-https://github.com/unexpectedpanda/retool-clonelists-metadata.git}"
RETOOL_FOLDERS=(clonelists metadata config)

usage() {
  cat <<USAGE
Usage: $0 <step> <arguments>

Steps:
  fetch <dir>             Clone libretro-database's DAT folders into <dir>, shallow
                          and sparse, and print the commit
  fetch-retool <dir>      Clone Retool's clone lists, metadata and config into
                          <dir>, shallow and sparse, and print the commit
  changed <out>           Exit 0 when <out>/manifest.json's files differ from the
                          newest published data pack's (or none is published yet),
                          1 when they're the same, and 3 when it can't tell
  release <out> <libretro> <retool>
                          Publish <out> as a data pack release built from
                          libretro-database and retool-clonelists-metadata at
                          those commits
USAGE
}

fail() {
  echo "$*" >&2
  exit 3
}

step_fetch() {
  local dir="$1"
  git clone --quiet --depth 1 --filter=blob:none --sparse "$LIBRETRO_URL" "$dir" >&2
  git -C "$dir" sparse-checkout set "${LIBRETRO_FOLDERS[@]}" >&2
  git -C "$dir" rev-parse HEAD
}

step_fetch_retool() {
  local dir="$1"
  git clone --quiet --depth 1 --filter=blob:none --sparse "$RETOOL_URL" "$dir" >&2
  git -C "$dir" sparse-checkout set "${RETOOL_FOLDERS[@]}" >&2
  git -C "$dir" rev-parse HEAD
}

# A manifest's DAT content hashes, sorted, so the order of the files doesn't count.
content_hashes() {
  jq -r '.files[].content_sha256' "$1" | sort
}

newest_pack_tag() {
  gh release list --limit 100 --json tagName,isDraft,isPrerelease \
    --jq '[.[] | select(.tagName | startswith("data-")) | select((.isDraft or .isPrerelease) | not)][0].tagName // empty'
}

step_changed() {
  local out="$1" ours tag previous theirs
  ours="$(content_hashes "$out/manifest.json")" || fail "$out/manifest.json can't be read"
  tag="$(newest_pack_tag)" || fail "The releases can't be listed"
  if [[ -z "$tag" ]]; then
    echo "No data pack is published yet."
    return 0
  fi
  previous="$(mktemp -d)"
  gh release download "$tag" --pattern manifest.json --dir "$previous" || fail "$tag's manifest can't be downloaded"
  theirs="$(content_hashes "$previous/manifest.json")" || fail "$tag's manifest can't be read"
  if [[ "$ours" == "$theirs" ]]; then
    echo "The files are the same as in $tag."
    return 1
  fi
  echo "The files changed since $tag."
}

# The date tag, or the date tag with .2, .3 and so on once it's taken.
next_tag() {
  local base="$1" tag="$1" n=1
  while gh release view "$tag" >/dev/null 2>&1; do
    n=$((n + 1))
    tag="$base.$n"
  done
  printf '%s\n' "$tag"
}

release_notes() {
  local commit="$1" retool="$2"
  cat <<NOTES
DATs from [libretro-database](https://github.com/libretro/libretro-database) at commit [$commit](https://github.com/libretro/libretro-database/tree/$commit), shared under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).

Clone lists, language metadata and edition tables from [retool-clonelists-metadata](https://github.com/unexpectedpanda/retool-clonelists-metadata) at commit [$retool](https://github.com/unexpectedpanda/retool-clonelists-metadata/tree/$retool), shared under the BSD-3-Clause license, which the pack carries as its license file.

Each file is compressed with xz. The arcade DATs are stored under the name of the emulator they're for, such as MAME 2003-Plus, since their own headers don't tell them apart. manifest.json lists every file with its source path, size and SHA-256 hashes.
NOTES
}

step_release() {
  local out="$1" commit="$2" retool="$3" version tag
  version="$(jq -r '.version' "$out/manifest.json")"
  tag="$(next_tag "data-$version")"
  gh release create "$tag" --latest=false --title "Data pack $version" --notes "$(release_notes "$commit" "$retool")" "$out"/*
}

main() {
  set -euo pipefail
  local step="${1:-}" needed
  case "$step" in
    fetch | fetch-retool | changed) needed=1 ;;
    release) needed=3 ;;
    -h | --help)
      usage
      return 0
      ;;
    *)
      usage >&2
      exit 2
      ;;
  esac
  shift
  if (($# != needed)); then
    usage >&2
    exit 2
  fi
  "step_${step//-/_}" "$@"
}

if [[ "${BASH_SOURCE[0]}" == "${0}" ]]; then
  main "$@"
fi
