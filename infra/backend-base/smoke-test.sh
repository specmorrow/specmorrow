#!/usr/bin/env bash
# Smoke-tests the final Jib-built image: ./smoke-test.sh <image>. Needs Docker and network access to github.com.
set -euo pipefail
image=${1:?usage: smoke-test.sh <image>}
volume=smoke-git-cache-$$
trap 'docker volume rm -f "$volume" >/dev/null' EXIT

[ "$(docker inspect -f '{{.Config.User}}' "$image")" = 10001 ] || { echo "user is not 10001"; exit 1; }

docker run --rm --entrypoint /usr/bin/java "$image" -version
docker run --rm --entrypoint /usr/bin/git "$image" --version

for exe in sh bash dash busybox apt apt-get dpkg; do
  for dir in /bin /usr/bin /sbin /usr/sbin; do
    # a missing executable makes docker run exit 126/127; any other status means it started
    status=0; docker run --rm --entrypoint "$dir/$exe" "$image" >/dev/null 2>&1 || status=$?
    [ "$status" -ge 126 ] || { echo "found $dir/$exe"; exit 1; }
  done
done

# Git's production environment (ADR sp-029): no system/global config, HOME inside the cache; fresh named volume.
docker run --rm -v "$volume:/var/cache/specmorrow/git" \
  -e HOME=/var/cache/specmorrow/git -e GIT_CONFIG_NOSYSTEM=1 -e GIT_CONFIG_GLOBAL=/dev/null \
  --entrypoint /usr/bin/git -w /var/cache/specmorrow/git "$image" init --bare repo.git
docker run --rm -v "$volume:/var/cache/specmorrow/git" \
  -e HOME=/var/cache/specmorrow/git -e GIT_CONFIG_NOSYSTEM=1 -e GIT_CONFIG_GLOBAL=/dev/null \
  --entrypoint /usr/bin/git -w /var/cache/specmorrow/git/repo.git "$image" \
  fetch --depth 1 https://github.com/specmorrow/specmorrow.git HEAD
docker run --rm -v "$volume:/var/cache/specmorrow/git" \
  --entrypoint /usr/bin/git -w /var/cache/specmorrow/git/repo.git "$image" cat-file -t FETCH_HEAD
echo "smoke test passed"
