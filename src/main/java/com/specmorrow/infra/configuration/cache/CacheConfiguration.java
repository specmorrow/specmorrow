package com.specmorrow.infra.configuration.cache;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.cache.interceptor.KeyGenerator;
import org.springframework.cache.support.NoOpCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@EnableCaching
@Configuration
@EnableConfigurationProperties(CacheProperties.class)
public class CacheConfiguration implements CachingConfigurer {

    @Bean
    public Caffeine caffeineConfig(final CacheProperties properties) {
        return Caffeine.newBuilder()
                .expireAfterWrite(properties.getDuration(), properties.getTimeUnit())
                .maximumSize(properties.getMaximumSize())
                .recordStats();
    }

    @Bean
    public CacheManager cacheManager(
            final @Value("${cache.enabled}") boolean cacheEnabled, final Caffeine caffeine) {
        if (!cacheEnabled) {
            return new NoOpCacheManager();
        }

        final CaffeineCacheManager caffeineCacheManager = new CaffeineCacheManager();
        caffeineCacheManager.setCaffeine(caffeine);
        return caffeineCacheManager;
    }

    @Bean
    @Override
    public KeyGenerator keyGenerator() {
        return new UserKeyGenerator();
    }
}
