#!/usr/bin/env bash
# Fetches every engine at the exact commit in sources.lock. usage: get-sources.sh <folder>
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); mkdir -p "$1"; cd "$1"
while read -r name url rev; do
  [ -n "$name" ] || continue; echo "== $name"
  [ -d "$name/.git" ] || { git init -q "$name"; git -C "$name" remote add origin "$url"; }
  git -C "$name" fetch -q --depth 1 origin "$rev"; git -C "$name" -c advice.detachedHead=false checkout -q -f FETCH_HEAD
  # mupen keeps a link to a submodule that it no longer declares, and git stops at it
  [ -f "$name/.gitmodules" ] || continue
  git -C "$name" submodule sync -q --recursive; git -C "$name" submodule update -q --init --recursive --depth 1 -j 4
done < "$here/sources.lock"
