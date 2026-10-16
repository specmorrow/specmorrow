package com.specmorrow.infra.configuration.github;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

/**
 * Limits for the private bare Git source cache (ADR sp-029 rule 8). Every value is validated at startup so a
 * deployment without a cache root or aggregate limit fails fast instead of acquiring unbounded source.
 */
@ConfigurationProperties("specmorrow.git")
public record GitSourceProperties(
        Path cacheRoot,
        URI baseUrl,
        String executable,
        Duration timeout,
        DataSize maxCacheSize,
        DataSize maxTotalSize,
        int maxConcurrentFetches,
        Duration idleRetention) {

    public GitSourceProperties {
        baseUrl = baseUrl == null ? URI.create("https://github.com") : baseUrl;
        executable = executable == null || executable.isBlank() ? "git" : executable;
        timeout = timeout == null ? Duration.ofSeconds(60) : timeout;
        maxCacheSize = maxCacheSize == null ? DataSize.ofMegabytes(256) : maxCacheSize;
        maxConcurrentFetches = maxConcurrentFetches == 0 ? 2 : maxConcurrentFetches;
        idleRetention = idleRetention == null ? Duration.ofDays(7) : idleRetention;
        if (cacheRoot == null || cacheRoot.toString().isBlank()) {
            throw new IllegalArgumentException("specmorrow.git.cache-root must be configured");
        }
        if (maxTotalSize == null || maxTotalSize.toBytes() <= 0) {
            throw new IllegalArgumentException("specmorrow.git.max-total-size must be a positive size");
        }
        // file: exists only so tests can serve local bare remotes; deployments use the GitHub HTTPS origin.
        if (!("https".equals(baseUrl.getScheme()) || "file".equals(baseUrl.getScheme()))
                || baseUrl.getUserInfo() != null || baseUrl.getQuery() != null) {
            throw new IllegalArgumentException("specmorrow.git.base-url must be an https URL without credentials");
        }
        if (timeout.isNegative() || timeout.isZero() || idleRetention.isNegative() || idleRetention.isZero()
                || maxCacheSize.toBytes() <= 0 || maxConcurrentFetches < 0
                || maxCacheSize.toBytes() > maxTotalSize.toBytes()) {
            throw new IllegalArgumentException("specmorrow.git limits must be positive and fit the total size");
        }
    }
}
