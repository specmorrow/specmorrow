package com.specmorrow.infra.configuration.cache;

import java.lang.reflect.Method;
import java.util.List;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import static org.assertj.core.api.Assertions.assertThat;

@Label("UserKeyGenerator property tests")
class UserKeyGeneratorPropertyTest {
    private static final Method ANY_METHOD = anyMethod();
    private static final java.time.Instant EXPIRY = java.time.Instant.parse("2026-08-20T10:00:00Z");
    private final UserKeyGenerator keyGenerator = new UserKeyGenerator();

    /** Verified to fail against a delimiter-only {@code String.join("|", params)} mutant. */
    @Property(tries = 1000)
    @Label("Should distinguish parameters regrouped across field boundaries")
    void mergingAdjacentParametersChangesTheKey(@ForAll("parameterLists") final List<String> parameters) {
        // Arrange
        final Object[] left = {parameters.get(0) + "|" + parameters.get(1), parameters.get(2)};
        final Object[] right = {parameters.get(0), parameters.get(1) + "|" + parameters.get(2)};
        authenticateAs("user");

        // Act / Assert
        try {
            assertThat(keyGenerator.generate(this, ANY_METHOD, left))
                    .isNotEqualTo(keyGenerator.generate(this, ANY_METHOD, right));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Provide
    Arbitrary<List<String>> parameterLists() {
        return Arbitraries.strings()
                .withChars(':', ';', '|', '0', '1', 'a', 'b')
                .ofMaxLength(5)
                .list()
                .ofSize(3);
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

    private static Method anyMethod() {
        try {
            return Object.class.getMethod("toString");
        } catch (final NoSuchMethodException e) {
            throw new IllegalStateException("Object#toString is always present", e);
        }
    }
}
