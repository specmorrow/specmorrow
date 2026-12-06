package com.specmorrow.security;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.specmorrow.BaseIntegrationTest;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Real JWT decoder: signed tokens are verified against a local JWK set, no MockMvc jwt() shortcut. */
@DisplayName("AudienceValidationTest")
class AudienceValidationTest extends BaseIntegrationTest {

    private static final String ISSUER = "http://issuer.test/realms/specmorrow";
    private static final String INITIALIZE =
            "{\"jsonrpc\":\"2.0\",\"id\":\"1\",\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-06-18\","
                    + "\"capabilities\":{},\"clientInfo\":{\"name\":\"itest\",\"version\":\"1\"}}}";

    private static final RSAKey KEY = generateKey();
    private static final HttpServer JWKS = startJwksServer();

    @DynamicPropertySource
    static void decoder(final DynamicPropertyRegistry registry) {
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> ISSUER);
        registry.add(
                "spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
                () -> "http://127.0.0.1:" + JWKS.getAddress().getPort() + "/jwks");
    }

    @AfterAll
    static void stop() {
        JWKS.stop(0);
    }

    @Nested
    @DisplayName("api")
    class Api {

        @Test
        @DisplayName("Should reject a signed token issued for another audience on /api")
        void rejectsOtherAudience() throws Exception {
            // Act / Assert
            mockMvc.perform(get("/api/projects").header("Authorization", "Bearer " + token("other-api")))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Should authenticate a signed token carrying the Specmorrow audience on /api")
        void acceptsSpecmorrowAudience() throws Exception {
            // Act / Assert
            mockMvc.perform(get("/api/projects").header("Authorization", "Bearer " + token("specmorrow-api")))
                    .andExpect(status().is2xxSuccessful());
        }
    }

    @Nested
    @DisplayName("mcp")
    class Mcp {

        @Test
        @DisplayName("Should reject a signed token issued for another audience on /mcp")
        void rejectsOtherAudience() throws Exception {
            // Act / Assert
            mockMvc.perform(initialize(token("other-api"))).andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Should accept a signed token carrying the Specmorrow audience on /mcp")
        void acceptsSpecmorrowAudience() throws Exception {
            // Act / Assert
            mockMvc.perform(initialize(token("specmorrow-api"))).andExpect(status().isOk());
        }
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder initialize(
            final String token) {
        return post("/mcp")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                .content(INITIALIZE);
    }

    private static String token(final String audience) {
        try {
            final Instant now = Instant.now();
            final JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(ISSUER)
                    .subject("subject-" + UUID.randomUUID())
                    .audience(List.of(audience))
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(now.plusSeconds(300)))
                    .build();
            final SignedJWT jwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(KEY.getKeyID()).build(), claims);
            jwt.sign(new RSASSASigner(KEY));
            return jwt.serialize();
        } catch (final Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static RSAKey generateKey() {
        try {
            return new RSAKeyGenerator(2048).keyID("itest").generate();
        } catch (final Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static HttpServer startJwksServer() {
        try {
            final HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            final byte[] body = new JWKSet(KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            server.createContext("/jwks", exchange -> {
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                try (java.io.OutputStream out = exchange.getResponseBody()) {
                    out.write(body);
                } catch (final IOException ignored) {
                    // client went away
                }
            });
            server.start();
            return server;
        } catch (final IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
