package com.specmorrow.infra.configuration.github;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class GitHubInstallationTokenService {
    private static final String ACCEPT = "application/vnd.github+json";
    private static final String USER_AGENT = "SpecMorrow";
    private static final String API_VERSION = "2022-11-28";
    private final GitHubAppProperties properties;
    private final GitHubFeignClient client;
    private final GitHubOutboundCallService outbound;

    /** The minimum permissions per use of a token (SP-O-0014). */
    public enum Purpose {
        READ_CONTENTS(Map.of("contents", "read")),
        READ_PULL_REQUESTS(Map.of("pull_requests", "read")),
        REVIEW_PULL_REQUESTS(Map.of("pull_requests", "write")),
        /** Branch, commit and pull request of a change proposal (SP-K-0013, ADR sp-041). */
        PROPOSE_CHANGE(Map.of("contents", "write", "pull_requests", "write"));

        private final Map<String, String> permissions;

        Purpose(final Map<String, String> permissions) {
            this.permissions = permissions;
        }
    }

    /** A token for one repository of the installation, limited to {@code purpose}. */
    public String token(final String appId, final long installationId, final String repository, final Purpose purpose) {
        final GitHubAppProperties.App app = app(appId);
        final String jwt = appJwt(app);
        final Map<String, Object> response =
                outbound.execute(
                        () ->
                                client.createInstallationToken(
                                        "Bearer " + jwt,
                                        ACCEPT,
                                        USER_AGENT,
                                        API_VERSION,
                                        installationId,
                                        Map.of("repositories", List.of(repository), "permissions", purpose.permissions)));
        final Object token = response.get("token");
        if (!(token instanceof String value) || value.isBlank()) {
            throw new GitHubClientException(502);
        }
        return value;
    }

    public long installationId(final String appId, final String owner, final String repository) {
        final GitHubAppProperties.App app = app(appId);
        final Map<String, Object> response =
                outbound.execute(
                        () ->
                                client.getRepositoryInstallation(
                                        "Bearer " + appJwt(app),
                                        ACCEPT,
                                        USER_AGENT,
                                        API_VERSION,
                                        owner,
                                        repository));
        final Object id = response.get("id");
        if (!(id instanceof Number value) || value.longValue() < 1) {
            throw new GitHubClientException(502);
        }
        return value.longValue();
    }

    private GitHubAppProperties.App app(final String appId) {
        return properties.apps().stream()
                .filter(candidate -> appId.equals(candidate.appId()))
                .findFirst()
                .filter(
                        candidate ->
                                candidate.privateKey() != null && !candidate.privateKey().isBlank())
                .orElseThrow(() -> new GitHubClientException(401));
    }

    private String appJwt(final GitHubAppProperties.App app) {
        try {
            final long now = Instant.now().getEpochSecond();
            final String header = encode("{\"alg\":\"RS256\",\"typ\":\"JWT\"}");
            final String claims =
                    encode(
                            "{\"iat\":"
                                    + (now - 60)
                                    + ",\"exp\":"
                                    + (now + 540)
                                    + ",\"iss\":\""
                                    + app.appId()
                                    + "\"}");
            final String unsigned = header + "." + claims;
            final Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initSign(privateKey(app.privateKey()));
            signature.update(unsigned.getBytes(StandardCharsets.US_ASCII));
            return unsigned
                    + "."
                    + Base64.getUrlEncoder().withoutPadding().encodeToString(signature.sign());
        } catch (final GeneralSecurityException | IllegalArgumentException exception) {
            throw new GitHubClientException(0);
        }
    }

    private PrivateKey privateKey(final String value) throws GeneralSecurityException {
        final boolean pkcs1 = value.contains("BEGIN RSA PRIVATE KEY");
        final String pem =
                value.replace("-----BEGIN RSA PRIVATE KEY-----", "")
                        .replace("-----END RSA PRIVATE KEY-----", "")
                        .replace("-----BEGIN PRIVATE KEY-----", "")
                        .replace("-----END PRIVATE KEY-----", "")
                        .replaceAll("\\s", "");
        byte[] encoded = Base64.getDecoder().decode(pem);
        if (pkcs1) {
            encoded =
                    sequence(
                            new byte[] {0x02, 0x01, 0x00},
                            sequence(
                                    new byte[] {
                                        0x06,
                                        0x09,
                                        0x2a,
                                        (byte) 0x86,
                                        0x48,
                                        (byte) 0x86,
                                        (byte) 0xf7,
                                        0x0d,
                                        0x01,
                                        0x01,
                                        0x01
                                    },
                                    new byte[] {0x05, 0x00}),
                            der((byte) 0x04, encoded));
        }
        return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(encoded));
    }

    private byte[] sequence(final byte[]... values) {
        final int size = Arrays.stream(values).mapToInt(value -> value.length).sum();
        final ByteArrayOutputStream content = new ByteArrayOutputStream(size);
        for (final byte[] value : values) {
            content.writeBytes(value);
        }
        return der((byte) 0x30, content.toByteArray());
    }

    private byte[] der(final byte tag, final byte[] value) {
        final ByteArrayOutputStream result = new ByteArrayOutputStream();
        result.write(tag);
        if (value.length < 128) {
            result.write(value.length);
        } else {
            final int length = value.length;
            int count = 0;
            for (int remaining = length; remaining > 0; remaining >>>= 8) {
                count++;
            }
            result.write(0x80 | count);
            for (int index = count - 1; index >= 0; index--) {
                result.write((length >>> (8 * index)) & 0xff);
            }
        }
        result.writeBytes(value);
        return result.toByteArray();
    }

    private String encode(final String value) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
