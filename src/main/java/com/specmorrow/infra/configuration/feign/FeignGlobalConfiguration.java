package com.specmorrow.infra.configuration.feign;

import feign.Client;
import feign.Logger;
import feign.hc5.ApacheHttp5Client;
import feign.slf4j.Slf4jLogger;
import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@EnableFeignClients("com.specmorrow")
@Configuration(proxyBeanMethods = false)
public class FeignGlobalConfiguration {
    @Bean
    public Logger.Level feignLoggerLevel() {
        return Logger.Level.BASIC;
    }

    @Bean
    public Logger feignLogger() {
        return new Slf4jLogger();
    }

    /**
     * feign-hc5's transport (Apache HttpClient 5) retries certain failed requests on its own,
     * transparently, below Feign's own {@code Retryer} — including, by default, some 503 responses
     * regardless of a {@code Retry-After} header. That's a second, hidden retry mechanism this
     * service does not want: retry policy is deliberately owned by each client's own
     * {@code @Retryable} wrapper (service-api-integration spec), scoped to a genuine transport
     * failure only. Disabling HttpClient5's automatic retries here, app-wide, is what makes that
     * scoping actually hold — otherwise a plain, non-retryable 4xx/5xx can still reach XE (or any
     * other Feign client) twice before this app's own code ever sees it.
     */
    @Bean
    public Client feignClient() {
        return new ApacheHttp5Client(HttpClientBuilder.create().disableAutomaticRetries().build());
    }
}
