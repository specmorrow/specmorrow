package com.specmorrow.common.configuration;

import java.time.Duration;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Retention for claims shared by state-changing operations; see {@code
 * openspec/specs/service-idempotency/spec.md}.
 */
@Data
@Component
@ConfigurationProperties(prefix = "specmorrow.idempotency-key")
public class IdempotencyKeyProperties {
    private Duration retention = Duration.ofDays(91);
}
