package com.specmorrow.infra.configuration.api;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

@Configuration
public class PagingConfiguration {
    @Bean
    public PagingJacksonHttpMessageConverter pagingJacksonHttpMessageConverter(
            final JsonMapper jsonMapper) {
        return new PagingJacksonHttpMessageConverter(jsonMapper);
    }
}
