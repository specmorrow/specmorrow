package com.specmorrow.common.service;

import java.time.Duration;
import java.time.Instant;

import com.specmorrow.common.configuration.IdempotencyKeyProperties;
import com.specmorrow.common.repository.IdempotencyKeyRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
@DisplayName("IdempotencyKeySweepService")
class IdempotencyKeySweepServiceTest {
    @Mock
    private IdempotencyKeyRepository repository;

    @Nested
    @DisplayName("sweepExpiredKeys")
    class SweepExpiredKeys {
        @Test
        @DisplayName("Should delete keys older than the configured retention window")
        void usesConfiguredRetention() {
            // Arrange
            final IdempotencyKeyProperties properties = new IdempotencyKeyProperties();
            final Duration retention = Duration.ofDays(13);
            properties.setRetention(retention);
            final Instant earliest = Instant.now().minus(retention);

            // Act
            new IdempotencyKeySweepService(repository, properties).sweepExpiredKeys();

            // Assert
            final ArgumentCaptor<Instant> threshold = ArgumentCaptor.forClass(Instant.class);
            verify(repository).deleteByCreatedAtBefore(threshold.capture());
            assertThat(threshold.getValue()).isBetween(earliest, Instant.now().minus(retention));
        }
    }
}
