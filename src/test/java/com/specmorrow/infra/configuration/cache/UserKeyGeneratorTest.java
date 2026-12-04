package com.specmorrow.infra.configuration.cache;

import java.lang.reflect.Method;
import java.time.Instant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Cache keys carry the caller, because the data behind them is authorization-scoped: two callers
 * asking the same question are entitled to different answers, and a key that omits the caller would
 * serve the first caller's page to the second (service-caching spec, "Per-user cache keys" — no
 * user can read another user's cached response).
 *
 * <p>Tested at the key generator rather than through an endpoint because no read is annotated
 * {@code @Cacheable} yet: the infrastructure is wired ahead of its first consumer. Pinning the
 * property here means the scoping cannot be lost between now and that first {@code @Cacheable}.
 */
@DisplayName("UserKeyGeneratorTest")
class UserKeyGeneratorTest {

    private static final Method ANY_METHOD = anyMethod();
    private static final Instant EXPIRY = Instant.parse("2026-08-20T10:00:00Z");

    private final UserKeyGenerator keyGenerator = new UserKeyGenerator();

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Nested
    @DisplayName("generate")
    class Generate {

        @Test
        @DisplayName("Should give two callers different keys for the same query")
        void separatesCallers() {
            // Arrange & Act — the same method and parameters, only the caller differs
            authenticateAs("project-owner");
            final Object first = keyGenerator.generate(this, ANY_METHOD, "ACTIVATED", 20);
            authenticateAs("project-member");
            final Object second = keyGenerator.generate(this, ANY_METHOD, "ACTIVATED", 20);

            // Assert
            assertThat(first).isNotEqualTo(second);
        }

        @Test
        @DisplayName("Should give one caller the same key for the same query, so the cache can hit")
        void isStableForOneCaller() {
            // Arrange
            authenticateAs("project-owner");

            // Act
            final Object first = keyGenerator.generate(this, ANY_METHOD, "ACTIVATED", 20);
            final Object second = keyGenerator.generate(this, ANY_METHOD, "ACTIVATED", 20);

            // Assert
            assertThat(first).isEqualTo(second);
        }

        @Test
        @DisplayName("Should give one caller different keys for different queries")
        void separatesQueries() {
            // Arrange
            authenticateAs("project-owner");

            // Act
            final Object first = keyGenerator.generate(this, ANY_METHOD, "ACTIVATED", 20);
            final Object second = keyGenerator.generate(this, ANY_METHOD, "CLOSED", 20);

            // Assert
            assertThat(first).isNotEqualTo(second);
        }

        @Test
        @DisplayName("Should never reuse an entry when there is no JWT to scope it to")
        void neverReusesAnonymousEntries() {
            // Act / Assert
            assertThat(keyGenerator.generate(this, ANY_METHOD, "ACTIVATED"))
                    .isNotEqualTo(keyGenerator.generate(this, ANY_METHOD, "ACTIVATED"));
        }
    }

    private static void authenticateAs(final String subject) {
        final Jwt jwt =
                Jwt.withTokenValue("token")
                        .header("alg", "none")
                        .subject(subject)
                        .expiresAt(EXPIRY)
                        .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    /** Any method will do — the generator keys on the caller and the parameters, not the method. */
    private static Method anyMethod() {
        try {
            return Object.class.getMethod("toString");
        } catch (final NoSuchMethodException e) {
            throw new IllegalStateException("Object#toString is always present", e);
        }
    }
}
