# Runtime base for the Jib-built image (see the jib block in build.gradle).
# GitSourceCache runs the git CLI to fetch repositories (ADR sp-029), and Jib cannot install packages.
# The final stage is distroless: no shell, no package manager. Git is copied in from a builder of the same Debian release.
# Versions and digests are pinned (ADR sp-022); a base or package update is an explicit change here.
FROM debian:13.5-slim@sha256:28de0877c2189802884ccd20f15ee41c203573bd87bb6b883f5f46362d24c5c2 AS git-builder
RUN apt-get update \
 && apt-get install -y --no-install-recommends git=1:2.47.3-0+deb13u1 ca-certificates \
 && rm -rf /var/lib/apt/lists/*
# Git's builtins are hardlinks of the git binary; git runs them itself, so drop the copies.
RUN find /usr/lib/git-core -samefile /usr/bin/git -delete \
 && mkdir -p /rootfs/usr/bin /rootfs/usr/lib/git-core /rootfs/usr/share /rootfs/etc/ssl \
 && cp /usr/bin/git /rootfs/usr/bin/ \
 && cp -a /usr/lib/git-core/. /rootfs/usr/lib/git-core/ \
 && cp -a /usr/share/git-core /rootfs/usr/share/ \
 && cp -a /etc/ssl/certs /rootfs/etc/ssl/ \
 && for lib in $(ldd /usr/bin/git /usr/lib/git-core/git-remote-http | awk '$3 ~ /^\// {print $3}' | sort -u); do \
      dir=$(readlink -f "$(dirname "$lib")"); mkdir -p "/rootfs$dir"; cp -L "$lib" "/rootfs$dir/"; \
    done \
 && mkdir -p -m 700 /cache

FROM gcr.io/distroless/java25-debian13@sha256:2b69a4e2c905ec18cdf267f4b3821ac9feaf737dae588a190f918079b380e434
COPY --from=git-builder /rootfs/ /
# A named volume mounted on the cache directory takes this owner when it is first created.
COPY --from=git-builder --chown=10001:10001 /cache /var/cache/specmorrow/git
USER 10001
