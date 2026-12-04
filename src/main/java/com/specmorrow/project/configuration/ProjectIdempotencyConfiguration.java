package com.specmorrow.project.configuration;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

@Configuration
@RequiredArgsConstructor
public class ProjectIdempotencyConfiguration {
    private static final String DEVELOPMENT_PEPPER = "specmorrow-local-project-idempotency-pepper";

    private final ProjectIdempotencyProperties properties;
    private final Environment environment;

    @PostConstruct
    public void validatePepper() {
        if (DEVELOPMENT_PEPPER.equals(properties.getPepper())
                && (environment.acceptsProfiles(Profiles.of("prod"))
                        || !environment.acceptsProfiles(Profiles.of("dev", "test", "itest")))) {
            throw new IllegalStateException(
                    "A production project idempotency pepper must be configured");
        }
    }
}
