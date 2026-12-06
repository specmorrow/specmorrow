#!/usr/bin/env bash
set -euo pipefail

version=$(sed -n 's/^version=//p' gradle.properties)
base_version=$(git show origin/main:gradle.properties | sed -n 's/^version=//p')

[[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "Invalid release version: $version" >&2; exit 1; }
grep -q "^## $version - " CHANGELOG.md || { echo "Missing CHANGELOG.md section for $version" >&2; exit 1; }
if git rev-parse -q --verify "refs/tags/$version" > /dev/null; then
  echo "Release tag $version already exists" >&2
  exit 1
fi
if [[ "$version" == "$base_version" ]] && git rev-parse -q --verify "refs/tags/$base_version" > /dev/null; then
  echo "Bump version from $base_version in this pull request" >&2
  exit 1
fi
