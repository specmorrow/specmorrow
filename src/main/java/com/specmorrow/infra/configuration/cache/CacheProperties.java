package com.specmorrow.infra.configuration.cache;

import java.util.concurrent.TimeUnit;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "cache")
public class CacheProperties {
    Integer duration;
    TimeUnit timeUnit;

    /**
     * Upper bound on cache entries. Prevents unbounded growth within the TTL window — notably from
     * per-invocation {@code anonymous-<uuid>} keys written by non-JWT (e.g. scheduled/system)
     * contexts, which are never read again.
     */
    Long maximumSize = 10_000L;
}
