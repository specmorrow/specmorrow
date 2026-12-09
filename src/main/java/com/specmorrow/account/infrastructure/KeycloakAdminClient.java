package com.specmorrow.account.infrastructure;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.specmorrow.account.configuration.KeycloakAdminProperties;
import com.specmorrow.account.exception.AccountNotFoundException;
import com.specmorrow.account.exception.DuplicateAccountUsernameException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
@RequiredArgsConstructor
@Slf4j
public class KeycloakAdminClient {
    private static final ParameterizedTypeReference<List<Map<String, Object>>> USER_LIST =
            new ParameterizedTypeReference<>() { };
    private static final ParameterizedTypeReference<List<Map<String, Object>>> ROLE_LIST =
            new ParameterizedTypeReference<>() { };
    private final KeycloakAdminProperties properties;
    private final RestClient client;

    public List<Map<String, Object>> users() {
        return call("list users", () -> client.get()
                .uri("/admin/realms/{realm}/users?max=1000", properties.realm())
                .header("Authorization", bearer())
                .retrieve()
                .body(USER_LIST));
    }

    public Map<String, Object> user(final String id) {
        try {
            return call("get user", () -> client.get()
                    .uri("/admin/realms/{realm}/users/{id}", properties.realm(), id)
                    .header("Authorization", bearer())
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() { }));
        } catch (final HttpClientErrorException.NotFound exception) {
            throw new AccountNotFoundException();
        }
    }

    public String create(final Map<String, Object> user) {
        try {
            final URI location = call("create user", () -> client.post()
                    .uri("/admin/realms/{realm}/users", properties.realm())
                    .header("Authorization", bearer())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(user)
                    .retrieve()
                    .toBodilessEntity()
                    .getHeaders()
                    .getLocation());
            if (location == null) {
                throw new RestClientException("Keycloak returned no location for the created user");
            }
            return location.getPath().transform(path -> path.substring(path.lastIndexOf('/') + 1));
        } catch (final HttpClientErrorException.Conflict exception) {
            throw new DuplicateAccountUsernameException();
        }
    }

    public void update(final String id, final Map<String, Object> user) {
        call("update user", () -> client.put()
                .uri("/admin/realms/{realm}/users/{id}", properties.realm(), id)
                .header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .body(user)
                .retrieve()
                .toBodilessEntity());
    }

    public List<Map<String, Object>> roleMappings(final String id) {
        return call("list role mappings", () -> client.get()
                .uri("/admin/realms/{realm}/users/{id}/role-mappings/realm", properties.realm(), id)
                .header("Authorization", bearer())
                .retrieve()
                .body(ROLE_LIST));
    }

    public Map<String, Object> role(final String role) {
        return call("get role", () -> client.get()
                .uri("/admin/realms/{realm}/roles/{role}", properties.realm(), role)
                .header("Authorization", bearer())
                .retrieve()
                .body(new ParameterizedTypeReference<>() { }));
    }

    public void addRoles(final String id, final List<Map<String, Object>> roles) {
        if (!roles.isEmpty()) {
            call("add roles", () -> client.post()
                    .uri(
                            "/admin/realms/{realm}/users/{id}/role-mappings/realm",
                            properties.realm(),
                            id)
                    .header("Authorization", bearer())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(roles)
                    .retrieve()
                    .toBodilessEntity());
        }
    }

    public void removeRoles(final String id, final List<Map<String, Object>> roles) {
        if (!roles.isEmpty()) {
            call("remove roles", () -> client.method(HttpMethod.DELETE)
                    .uri(
                            "/admin/realms/{realm}/users/{id}/role-mappings/realm",
                            properties.realm(),
                            id)
                    .header("Authorization", bearer())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(roles)
                    .retrieve()
                    .toBodilessEntity());
        }
    }

    public void setPassword(final String id, final String password) {
        call("set password", () -> client.put()
                .uri("/admin/realms/{realm}/users/{id}/reset-password", properties.realm(), id)
                .header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("type", "password", "temporary", false, "value", password))
                .retrieve()
                .toBodilessEntity());
    }

    /**
     * Runs one Keycloak call and logs a failure with its operation and status only: never the request, which
     * holds personal data and passwords. The exception is rethrown unchanged so callers keep their own mapping.
     */
    private <T> T call(final String operation, final Supplier<T> request) {
        try {
            return request.get();
        } catch (final HttpStatusCodeException exception) {
            log.warn("Keycloak admin call '{}' failed with status {}",
                    operation, exception.getStatusCode().value(), exception);
            throw exception;
        } catch (final RestClientException exception) {
            log.warn("Keycloak admin call '{}' failed", operation, exception);
            throw exception;
        }
    }

    private String bearer() {
        final LinkedMultiValueMap<String, String> form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", properties.clientId());
        form.add("client_secret", properties.clientSecret());
        // Not wrapped in call(): every caller already is, and a token failure would be logged twice.
        final Map<String, Object> token = client.post()
                .uri("/realms/{realm}/protocol/openid-connect/token", properties.realm())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(new ParameterizedTypeReference<>() { });
        if (token == null || !(token.get("access_token") instanceof String accessToken)) {
            throw new RestClientException("Keycloak returned no access token");
        }
        return "Bearer " + accessToken;
    }
}
