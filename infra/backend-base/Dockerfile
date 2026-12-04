# Runtime base for the Jib-built image (see the jib block in build.gradle).
# GitSourceCache runs the git CLI to fetch repositories (ADR sp-029), and Jib cannot install packages.
# Versions are pinned (ADR sp-022); a base or package update is an explicit change here.
FROM eclipse-temurin:25.0.5.1_2-jre-noble
RUN apt-get update \
 && apt-get install -y --no-install-recommends git=1:2.43.0-1ubuntu7.5 \
 && rm -rf /var/lib/apt/lists/* \
 && useradd --system --uid 10001 --no-create-home specmorrow \
 && install -d -o specmorrow -g specmorrow -m 700 /var/cache/specmorrow/git
# A named volume mounted on the cache directory takes this owner when it is first created.
USER 10001
