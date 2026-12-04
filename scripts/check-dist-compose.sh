#!/usr/bin/env bash
# Renders infra/dist/compose.yaml with the bundled Keycloak and with an existing one, and checks the result
# (openspec/specs/service-distribution). Needs Docker Compose 2.20 or later; starts no containers.
set -euo pipefail

cd "$(dirname "$0")/.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
status=0

render() { # <env file> <args...>: compose output, with no variable from the caller's shell
  env -i PATH="$PATH" HOME="$HOME" ${DOCKER_HOST:+DOCKER_HOST="$DOCKER_HOST"} \
    docker compose --env-file "$1" -f infra/dist/compose.yaml "${@:2}"
}

expect() { # <case> <output> <expected line>...
  local name=$1 output=$2
  shift 2
  for line in "$@"; do
    if ! grep -qxF -- "$line" <<<"$output"; then
      echo "$name: missing '$line'" >&2
      status=1
    fi
  done
}

# The default install runs the bundled Keycloak.
cp infra/dist/.env.example "$work/bundled.env"
expect "bundled services" "$(render "$work/bundled.env" config --services | sort)" \
  keycloak keycloak-db postgres specmorrow
bundled=$(render "$work/bundled.env" config | sed 's/^ *//')
expect "bundled defaults" "$bundled" \
  "KEYCLOAK_AUTHORITY: https://auth.example.com/realms/specmorrow" \
  "KEYCLOAK_ISSUER_URIS: https://auth.example.com/realms/specmorrow" \
  "KEYCLOAK_JWK_SET_URI: http://keycloak:8080/realms/specmorrow/protocol/openid-connect/certs" \
  "KEYCLOAK_ADMIN_BASE_URL: http://keycloak:8080" \
  "KEYCLOAK_ADMIN_REALM: specmorrow" \
  "KEYCLOAK_CLIENT_ID: specmorrow-web" \
  "KEYCLOAK_ADMIN_CLIENT_ID: specmorrow-admin"
if grep -qE '^KEYCLOAK_ADMIN(_USERNAME|_PASSWORD)?:' <<<"$bundled"; then
  echo "bundled defaults: Specmorrow receives the bootstrap admin credentials" >&2
  status=1
fi

# An existing Keycloak in another realm: no Keycloak containers.
grep -vE '^(COMPOSE_PROFILES|KEYCLOAK_URL|KEYCLOAK_DB_PASSWORD|KEYCLOAK_ADMIN|KEYCLOAK_ADMIN_PASSWORD)=' \
  infra/dist/.env.example >"$work/existing.env"
cat >>"$work/existing.env" <<'EOF'
KEYCLOAK_URL=https://sso.example.com
KEYCLOAK_INTERNAL_URL=https://sso.example.com
KEYCLOAK_REALM=engineering
EOF
expect "existing services" "$(render "$work/existing.env" config --services | sort)" postgres specmorrow
existing=$(render "$work/existing.env" config | sed 's/^ *//')
expect "existing realm" "$existing" \
  "KEYCLOAK_AUTHORITY: https://sso.example.com/realms/engineering" \
  "KEYCLOAK_ISSUER_URIS: https://sso.example.com/realms/engineering" \
  "KEYCLOAK_JWK_SET_URI: https://sso.example.com/realms/engineering/protocol/openid-connect/certs" \
  "KEYCLOAK_ADMIN_BASE_URL: https://sso.example.com" \
  "KEYCLOAK_ADMIN_REALM: engineering"

# The admin client secret is required.
grep -v '^KEYCLOAK_ADMIN_CLIENT_SECRET=' infra/dist/.env.example >"$work/no-secret.env"
if output=$(render "$work/no-secret.env" config 2>&1); then
  echo "no secret: compose accepted a missing KEYCLOAK_ADMIN_CLIENT_SECRET" >&2
  status=1
elif ! grep -q KEYCLOAK_ADMIN_CLIENT_SECRET <<<"$output"; then
  echo "no secret: the error does not name KEYCLOAK_ADMIN_CLIENT_SECRET: $output" >&2
  status=1
fi

exit "$status"
