package com.specmorrow.common.configuration;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Idempotency key properties")
class IdempotencyKeyPropertiesTest {

    @Nested
    @DisplayName("binding")
    class Binding {
        @Test
        @DisplayName("Should bind retention from the Specmorrow configuration prefix")
        void bindsConfiguredRetention() {
            // Arrange
            final Binder binder =
                    new Binder(
                            new MapConfigurationPropertySource(
                                    Map.of("specmorrow.idempotency-key.retention", "30d")));

            // Act
            final IdempotencyKeyProperties properties =
                    binder.bind(
                                    "specmorrow.idempotency-key",
                                    Bindable.of(IdempotencyKeyProperties.class))
                            .get();

            // Assert
            assertThat(properties.getRetention()).isEqualTo(Duration.ofDays(30));
        }
    }
}
