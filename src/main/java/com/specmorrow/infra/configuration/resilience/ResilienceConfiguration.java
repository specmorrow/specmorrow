package com.specmorrow.infra.configuration.resilience;

import org.springframework.context.annotation.Configuration;
import org.springframework.resilience.annotation.EnableResilientMethods;

/**
 * Enables Spring Framework's native {@code @Retryable}/{@code @ConcurrencyLimit} method annotations
 * app-wide. Deliberately not on {@code FeignGlobalConfiguration}: this mechanism proxies any Spring
 * bean method it annotates, not only Feign-backed ones, even though every caller of it today
 * happens to wrap a Feign client (see this package's Javadoc for the convention).
 */
@EnableResilientMethods
@Configuration
public class ResilienceConfiguration { }
