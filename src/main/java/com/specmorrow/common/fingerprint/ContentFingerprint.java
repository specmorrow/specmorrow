package com.specmorrow.common.fingerprint;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** Canonically encodes request content used by the service's idempotency claims. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ContentFingerprint {
    private static final String DIGEST_ALGORITHM = "SHA-256";

    private static final String NULL_MARKER = "~;";

    /**
     * Length-prefix framing keeps distinct tuples from sharing an encoding; see {@code
     * openspec/specs/service-idempotency/spec.md}.
     */
    public static String canonicalize(final String... fields) {
        final StringBuilder builder = new StringBuilder();
        for (final String field : fields) {
            if (field == null) {
                builder.append(NULL_MARKER);
                continue;
            }
            builder.append(field.length()).append(':').append(field).append(';');
        }
        return builder.toString();
    }

    public static String sha256Hex(final String... fields) {
        return hex(digest(canonicalize(fields)));
    }

    public static String hmacSha256Hex(final String pepper, final String... fields) {
        try {
            final Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(pepper.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return hex(mac.doFinal(canonicalize(fields).getBytes(StandardCharsets.UTF_8)));
        } catch (final java.security.GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 not available", e);
        }
    }

    private static byte[] digest(final String content) {
        try {
            return MessageDigest.getInstance(DIGEST_ALGORITHM)
                    .digest(content.getBytes(StandardCharsets.UTF_8));
        } catch (final NoSuchAlgorithmException e) {
            throw new IllegalStateException(DIGEST_ALGORITHM + " not available", e);
        }
    }

    private static String hex(final byte[] bytes) {
        return HexFormat.of().formatHex(bytes);
    }
}
