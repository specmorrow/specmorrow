package com.specmorrow.security;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.springframework.test.context.DynamicPropertyRegistry;

/** Signs real tokens and serves their public key, so tests exercise the production JWT decoder. */
public final class TestJwks {
    public static final String ISSUER = "http://issuer.test/realms/specmorrow";

    private static final RSAKey KEY = generateKey();
    private static final HttpServer SERVER = startServer();

    private TestJwks() { }

    /** Points the resource server at the local key set; call from a {@code @DynamicPropertySource} method. */
    public static void register(final DynamicPropertyRegistry registry) {
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> ISSUER);
        registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
                () -> "http://127.0.0.1:" + SERVER.getAddress().getPort() + "/jwks");
    }

    public static String token(final String audience) {
        return token("subject-" + UUID.randomUUID(), audience);
    }

    public static String token(final String subject, final String audience, final String... roles) {
        try {
            final Instant now = Instant.now();
            final JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                    .issuer(ISSUER)
                    .subject(subject)
                    .audience(List.of(audience))
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(now.plusSeconds(600)));
            if (roles.length > 0) {
                claims.claim("realm_access", Map.of("roles", List.of(roles)));
            }
            final SignedJWT jwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(KEY.getKeyID()).build(), claims.build());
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

    private static HttpServer startServer() {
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
