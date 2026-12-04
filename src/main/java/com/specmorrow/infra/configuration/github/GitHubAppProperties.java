package com.specmorrow.infra.configuration.github;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("specmorrow.github")
public record GitHubAppProperties(String apiBaseUrl, List<App> apps) {
    public GitHubAppProperties {
        apps = apps == null ? List.of() : List.copyOf(apps);
    }

    public record App(String appId, String privateKey) { }
}
