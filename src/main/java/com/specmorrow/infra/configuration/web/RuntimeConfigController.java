package com.specmorrow.infra.configuration.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

/**
 * Serves the Angular app's OIDC settings as a script, so one image runs against any Keycloak
 * (ADR sp-036). Not part of the OpenAPI contract: it is loaded by {@code index.html}, not called by
 * API clients.
 */
@RestController
public class RuntimeConfigController {

    private final String script;

    public RuntimeConfigController(
            final JsonMapper jsonMapper,
            @Value("${specmorrow.keycloak.authority}") final String authority,
            @Value("${specmorrow.keycloak.client-id}") final String clientId) {
        // JSON encoding keeps a configured value from breaking out of the script.
        this.script =
                "window.__SPECMORROW_CONFIG__ = "
                        + jsonMapper.writeValueAsString(new RuntimeConfig(authority, clientId))
                        + ";\n";
    }

    record RuntimeConfig(String keycloakAuthority, String keycloakClientId) { }

    @GetMapping(value = "/runtime-config.js", produces = "text/javascript")
    public ResponseEntity<String> runtimeConfig() {
        return ResponseEntity.ok().cacheControl(CacheControl.noCache()).body(script);
    }
}
