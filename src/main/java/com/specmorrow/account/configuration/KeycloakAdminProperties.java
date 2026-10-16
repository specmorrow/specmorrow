package com.specmorrow.account.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "specmorrow.keycloak.admin")
public record KeycloakAdminProperties(
        String baseUrl, String realm, String clientId, String clientSecret) { }
