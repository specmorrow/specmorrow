package com.specmorrow.infra.configuration.json;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL;
import static tools.jackson.core.StreamReadFeature.INCLUDE_SOURCE_IN_LOCATION;
import static tools.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS;
import static tools.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES;
import static tools.jackson.databind.SerializationFeature.WRITE_SINGLE_ELEM_ARRAYS_UNWRAPPED;
import static tools.jackson.databind.cfg.DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS;

/**
 * Customizes Spring Boot's auto-configured Jackson 3 {@code JsonMapper}. Jackson 3 has java.time,
 * JDK8 Optional and constructor-parameter-name support built in, so — unlike the Jackson 2 setup
 * this replaces — no datatype modules need registering, and Boot's own ProblemDetail mixin stays in
 * place because we no longer build a competing mapper.
 */
@Configuration
public class JsonMapperConfiguration {
    @Bean
    public JsonMapperBuilderCustomizer jsonCustomizer() {
        return builder -> {
            builder.enable(FAIL_ON_TRAILING_TOKENS);
            builder.changeDefaultPropertyInclusion(incl -> incl.withValueInclusion(NON_NULL));
            builder.disable(WRITE_SINGLE_ELEM_ARRAYS_UNWRAPPED);
            builder.disable(WRITE_DATES_AS_TIMESTAMPS);
            builder.disable(FAIL_ON_UNKNOWN_PROPERTIES);
            // Explicitly disable INCLUDE_SOURCE_IN_LOCATION: it embeds a snippet of the offending
            // source JSON into parse-error messages. Request bodies can carry personal data, so
            // echoing them into error responses or logs would violate the service-error-handling
            // spec ("detail SHALL NOT carry PII"). Disable explicitly so the intent holds
            // regardless of the Jackson version's default.
            builder.disable(INCLUDE_SOURCE_IN_LOCATION);
        };
    }
}
