package com.specmorrow.infra.configuration.cache;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Optional;

import org.springframework.cache.interceptor.KeyGenerator;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import static java.util.UUID.randomUUID;

/**
 * All cache entries need to be cached from the user perspective. For this we take the authenticated
 * user (sub) as the key paired with the expiration date of the token
 */
public class UserKeyGenerator implements KeyGenerator {
    @Override
    public Object generate(final Object target, final Method method, final Object... params) {
        final String userPart =
                Optional.ofNullable(SecurityContextHolder.getContext().getAuthentication())
                        .filter(JwtAuthenticationToken.class::isInstance)
                        .map(JwtAuthenticationToken.class::cast)
                        .map(
                                userToken -> {
                                    final long timestamp =
                                            Optional.ofNullable(userToken.getToken().getExpiresAt())
                                                    .map(Instant::getEpochSecond)
                                                    .orElseGet(
                                                            () -> Instant.now().getEpochSecond());
                                    return String.join(
                                            "-", userToken.getName(), String.valueOf(timestamp));
                                })
                        // Add random uuid as a fallback to ensure the response is not cached
                        .orElseGet(() -> "anonymous-%s".formatted(randomUUID()));

        final String paramPart = params.length > 0 ? sha256Hex(canonicalize(params)) : "no-params";
        return String.join("::", userPart, paramPart);
    }

    /**
     * An unambiguous encoding of the parameters, hashed to a full-width digest rather than a 32-bit
     * {@code Arrays.deepHashCode} (which could collide distinct parameter sets). Each element is
     * tagged with its runtime type and length-prefixed, with an explicit null marker, so that value
     * representations cannot run together (e.g. {@code ["a", "b"]} and {@code ["a, b"]} produce
     * different encodings, unlike {@code Arrays.deepToString}).
     */
    private static String canonicalize(final Object... params) {
        final StringBuilder builder = new StringBuilder();
        for (final Object param : params) {
            if (param == null) {
                builder.append("null;");
                continue;
            }
            final String repr =
                    param.getClass().isArray()
                            ? Arrays.deepToString(new Object[] {param})
                            : String.valueOf(param);
            builder.append(param.getClass().getName())
                    .append(':')
                    .append(repr.length())
                    .append(':')
                    .append(repr)
                    .append(';');
        }
        return builder.toString();
    }

    private static String sha256Hex(final String value) {
        try {
            final MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (final NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
