package com.specmorrow.account.configuration;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties(KeycloakAdminProperties.class)
public class AccountConfiguration {
    @Bean
    RestClient keycloakRestClient(final KeycloakAdminProperties properties) {
        return RestClient.builder().baseUrl(properties.baseUrl()).build();
    }
}
