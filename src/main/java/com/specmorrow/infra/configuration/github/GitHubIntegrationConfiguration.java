package com.specmorrow.infra.configuration.github;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({GitHubAppProperties.class, GitSourceProperties.class})
public class GitHubIntegrationConfiguration { }
