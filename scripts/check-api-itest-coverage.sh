#!/usr/bin/env bash
set -euo pipefail

root="${1:-.}"
operations=$(find "$root/openapi/paths" -type f -name '*.yaml' \
  -exec grep -Eho '^[[:space:]]*operationId: [A-Za-z][A-Za-z0-9_]*' {} + | awk '{print $2}' | sort -u)
status=0
checked=0

while IFS= read -r operation; do
  [ -n "$operation" ] || continue
  checked=$((checked + 1))
  test_class="$(printf '%s' "$operation" | awk '{print toupper(substr($0, 1, 1)) substr($0, 2)}')Test.java"
  test_file=$(find "$root/src/itest/java" -name "$test_class" -print -quit)
  if [ -z "$test_file" ]; then
    echo "missing integration test class $test_class for OpenAPI operation $operation" >&2
    status=1
  elif ! grep -Fq "@DisplayName(\"$operation\")" "$test_file"; then
    echo "missing @DisplayName(\"$operation\") in $test_file" >&2
    status=1
  fi
done <<< "$operations"

if [ "$checked" -eq 0 ]; then
  echo "no OpenAPI operations found under $root/openapi/paths" >&2
  exit 1
fi

[ "$status" -ne 0 ] || echo "verified integration-test names for $checked OpenAPI operations"
exit "$status"
