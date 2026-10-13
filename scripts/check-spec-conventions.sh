#!/usr/bin/env bash
set -euo pipefail

registry="${SPEC_PREFIXES_CONF:-openspec/spec-prefixes.conf}"
status=0

for spec in "$@"; do
  [ -f "$spec" ] || continue

  if ! sed -n '1,/^---$/p' "$spec" | grep -q '^sidebar_label:'; then
    echo "missing sidebar_label: $spec" >&2
    status=1
  fi

  capability=$(basename "$(dirname "$spec")")
  prefix=$(grep -E "^${capability}=" "$registry" 2>/dev/null | cut -d= -f2- || true)
  [ -n "$prefix" ] || continue

  ids=$(grep '^### Requirement:' "$spec" | sed -n 's/.*\('"$prefix"'-[0-9][0-9][0-9][0-9]\).*/\1/p')
  headings=$(grep -c '^### Requirement:' "$spec" || true)
  found=$(printf '%s\n' "$ids" | sed '/^$/d' | wc -l | tr -d ' ')
  if [ "$found" -ne "$headings" ]; then
    echo "missing requirement id: $spec" >&2
    status=1
  fi
  duplicates=$(printf '%s\n' "$ids" | sort | uniq -d)
  if [ -n "$duplicates" ]; then
    echo "duplicate requirement id(s) in $spec: $duplicates" >&2
    status=1
  fi
done

# sp-038: a requirement title that an active change adds or modifies names no HTTP verb with a path
# and no status code. Archived changes and main specs are not scanned.
for delta in "${OPENSPEC_CHANGES_DIR:-openspec/changes}"/*/specs/*/spec.md; do
  [ -f "$delta" ] || continue
  while IFS= read -r title; do
    text=$(printf '%s\n' "$title" | sed -E 's/^### Requirement: (`[A-Z]+(-[A-Z]+)*-[0-9]{4}` )?//')
    if printf '%s\n' "$text" | grep -Eq '\b(GET|HEAD|POST|PUT|PATCH|DELETE|OPTIONS|CONNECT|TRACE) /' \
      || printf '%s\n' "$text" | grep -Eiq '(\b(HTTP|status|code|returns?|responds?|answers?|gets?|with)( the| a)?( status| code)* |`)[1-5][0-9]{2}\b'; then
      echo "requirement title names an HTTP verb with a path or a status code (sp-038): $delta: $title" >&2
      status=1
    fi
  done < <(awk '/^## /{on=($0 ~ /^## (ADDED|MODIFIED) Requirements/)} on && /^### Requirement:/' "$delta")
done

exit "$status"
