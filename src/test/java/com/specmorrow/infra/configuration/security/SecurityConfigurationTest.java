package com.specmorrow.infra.configuration.security;

import java.net.URI;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SecurityConfiguration")
class SecurityConfigurationTest {

    private static final String PUBLIC_ISSUER = "https://specmorrow.example.com/realms/specmorrow";
    private static final String LAN_ISSUER = "https://specmorrow.lan.example/realms/specmorrow";

    private final OAuth2TokenValidator<Jwt> validator =
            SecurityConfiguration.trustedIssuers(List.of(PUBLIC_ISSUER, LAN_ISSUER));

    @Nested
    @DisplayName("trustedIssuers")
    class TrustedIssuers {

        @Test
        @DisplayName("Should accept a token from a second trusted issuer")
        void acceptsSecondTrustedIssuer() throws Exception {
            assertThat(validator.validate(token(URI.create(LAN_ISSUER).toURL())).hasErrors()).isFalse();
        }

        @Test
        @DisplayName("Should reject a token from an untrusted issuer")
        void rejectsUntrustedIssuer() {
            assertThat(validator.validate(token("https://evil.example/realms/specmorrow")).hasErrors()).isTrue();
        }

        @Test
        @DisplayName("Should reject a token without an issuer")
        void rejectsMissingIssuer() {
            final Jwt jwt = Jwt.withTokenValue("token").header("alg", "none").subject("user").build();

            assertThat(validator.validate(jwt).hasErrors()).isTrue();
        }
    }

    private static Jwt token(final Object issuer) {
        return Jwt.withTokenValue("token").header("alg", "none").claim("iss", issuer).build();
    }
}
