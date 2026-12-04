package com.specmorrow.account.infrastructure;

import java.util.List;
import java.util.Map;

import com.specmorrow.account.configuration.KeycloakAdminProperties;
import com.specmorrow.account.exception.AccountNotFoundException;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

@Component
public class KeycloakAdminClient {
    private static final ParameterizedTypeReference<List<Map<String, Object>>> USER_LIST =
            new ParameterizedTypeReference<>() { };
    private static final ParameterizedTypeReference<List<Map<String, Object>>> ROLE_LIST =
            new ParameterizedTypeReference<>() { };
    private final KeycloakAdminProperties properties;
    private final RestClient client;

    public KeycloakAdminClient(final KeycloakAdminProperties properties) {
        this.properties = properties;
        this.client = RestClient.builder().baseUrl(properties.baseUrl()).build();
    }

    public List<Map<String, Object>> users() {
        return client.get()
                .uri("/admin/realms/{realm}/users?max=1000", properties.realm())
                .header("Authorization", bearer())
                .retrieve()
                .body(USER_LIST);
    }

    public Map<String, Object> user(final String id) {
        try {
            return client.get()
                    .uri("/admin/realms/{realm}/users/{id}", properties.realm(), id)
                    .header("Authorization", bearer())
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() { });
        } catch (final org.springframework.web.client.HttpClientErrorException.NotFound exception) {
            throw new AccountNotFoundException();
        }
    }

    public String create(final Map<String, Object> user) {
        return client.post()
                .uri("/admin/realms/{realm}/users", properties.realm())
                .header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .body(user)
                .retrieve()
                .toBodilessEntity()
                .getHeaders()
                .getLocation()
                .getPath()
                .replaceAll(".*/", "");
    }

    public void update(final String id, final Map<String, Object> user) {
        client.put()
                .uri("/admin/realms/{realm}/users/{id}", properties.realm(), id)
                .header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .body(user)
                .retrieve()
                .toBodilessEntity();
    }

    public List<Map<String, Object>> roleMappings(final String id) {
        return client.get()
                .uri("/admin/realms/{realm}/users/{id}/role-mappings/realm", properties.realm(), id)
                .header("Authorization", bearer())
                .retrieve()
                .body(ROLE_LIST);
    }

    public Map<String, Object> role(final String role) {
        return client.get()
                .uri("/admin/realms/{realm}/roles/{role}", properties.realm(), role)
                .header("Authorization", bearer())
                .retrieve()
                .body(new ParameterizedTypeReference<>() { });
    }

    public void addRoles(final String id, final List<Map<String, Object>> roles) {
        if (!roles.isEmpty()) {
            client.post()
                    .uri(
                            "/admin/realms/{realm}/users/{id}/role-mappings/realm",
                            properties.realm(),
                            id)
                    .header("Authorization", bearer())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(roles)
                    .retrieve()
                    .toBodilessEntity();
        }
    }

    public void removeRoles(final String id, final List<Map<String, Object>> roles) {
        if (!roles.isEmpty()) {
            client.method(org.springframework.http.HttpMethod.DELETE)
                    .uri(
                            "/admin/realms/{realm}/users/{id}/role-mappings/realm",
                            properties.realm(),
                            id)
                    .header("Authorization", bearer())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(roles)
                    .retrieve()
                    .toBodilessEntity();
        }
    }

    public void setPassword(final String id, final String password) {
        client.put()
                .uri("/admin/realms/{realm}/users/{id}/reset-password", properties.realm(), id)
                .header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("type", "password", "temporary", false, "value", password))
                .retrieve()
                .toBodilessEntity();
    }

    private String bearer() {
        final LinkedMultiValueMap<String, String> form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", properties.clientId());
        form.add("client_secret", properties.clientSecret());
        final Map<String, Object> token =
                client.post()
                        .uri("/realms/{realm}/protocol/openid-connect/token", properties.realm())
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .body(form)
                        .retrieve()
                        .body(new ParameterizedTypeReference<>() { });
        return "Bearer " + token.get("access_token");
    }
}
