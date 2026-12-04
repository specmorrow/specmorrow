package com.specmorrow.common.service;

import java.util.Optional;

import com.specmorrow.common.entity.IdempotencyKey;
import com.specmorrow.common.exception.ConcurrentIdempotentRequestException;
import com.specmorrow.common.repository.IdempotencyKeyRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("IdempotencyClaimService")
class IdempotencyClaimServiceTest {
    @Mock
    private IdempotencyKeyRepository repository;

    private IdempotencyClaimService service() {
        return new IdempotencyClaimService(repository);
    }

    @Nested
    @DisplayName("claim")
    class Claim {
        @Test
        @DisplayName("Should leave the repository untouched when no key is supplied")
        void noKey() {
            // Act
            final IdempotencyClaimService.Claim claim = service().claim(null, "CREATE", "fp");

            // Assert
            assertThat(claim.isReplay()).isFalse();
            assertThat(claim.claimedId()).isNull();
            verifyNoInteractions(repository);
        }

        @Test
        @DisplayName("Should reserve a fresh key for its operation and fingerprint")
        void freshClaim() {
            // Arrange
            when(repository.findByIdempotencyKeyAndOperation("key", "CREATE"))
                    .thenReturn(Optional.empty());
            when(repository.saveAndFlush(any(IdempotencyKey.class)))
                    .thenAnswer(
                            invocation -> {
                                final IdempotencyKey key = invocation.getArgument(0);
                                assertThat(key.getIdempotencyKey()).isEqualTo("key");
                                assertThat(key.getOperation()).isEqualTo("CREATE");
                                assertThat(key.getContentFingerprint()).isEqualTo("fp");
                                assertThat(key.getCreatedAt()).isNotNull();
                                return IdempotencyKey.builder().id(7L).build();
                            });

            // Act
            final IdempotencyClaimService.Claim claim = service().claim("key", "CREATE", "fp");

            // Assert
            assertThat(claim.isReplay()).isFalse();
            assertThat(claim.claimedId()).isEqualTo(7L);
        }

        @Test
        @DisplayName("Should replay a matching claim without reporting a mismatch")
        void matchingClaim() {
            // Arrange
            final IdempotencyKey existing =
                    IdempotencyKey.builder().id(42L).contentFingerprint("fp").build();
            when(repository.findByIdempotencyKeyAndOperation("key", "CREATE"))
                    .thenReturn(Optional.of(existing));

            // Act
            final IdempotencyClaimService.Claim claim = service().claim("key", "CREATE", "fp");

            // Assert
            assertThat(claim.isReplay()).isTrue();
            assertThat(claim.existing()).isSameAs(existing);
            assertThat(claim.contentMismatch()).isFalse();
        }

        @Test
        @DisplayName("Should flag different content for the caller to handle after authorization")
        void contentMismatch() {
            // Arrange
            final IdempotencyKey existing =
                    IdempotencyKey.builder().id(42L).contentFingerprint("old").build();
            when(repository.findByIdempotencyKeyAndOperation("key", "CREATE"))
                    .thenReturn(Optional.of(existing));

            // Act
            final IdempotencyClaimService.Claim claim = service().claim("key", "CREATE", "new");

            // Assert
            assertThat(claim.isReplay()).isTrue();
            assertThat(claim.contentMismatch()).isTrue();
        }

        @Test
        @DisplayName("Should allow an operation to opt out of content comparison")
        void noFingerprint() {
            // Arrange
            final IdempotencyKey existing =
                    IdempotencyKey.builder().id(42L).contentFingerprint("old").build();
            when(repository.findByIdempotencyKeyAndOperation("key", "CREATE"))
                    .thenReturn(Optional.of(existing));

            // Act
            final IdempotencyClaimService.Claim claim = service().claim("key", "CREATE", null);

            // Assert
            assertThat(claim.contentMismatch()).isFalse();
        }

        @Test
        @DisplayName(
                "Should report a retryable conflict when another request reserves the key first")
        void concurrentClaim() {
            // Arrange
            when(repository.findByIdempotencyKeyAndOperation("key", "CREATE"))
                    .thenReturn(Optional.empty());
            when(repository.saveAndFlush(any(IdempotencyKey.class)))
                    .thenThrow(new DataIntegrityViolationException("duplicate"));

            // Act / Assert
            assertThatThrownBy(() -> service().claim("key", "CREATE", "fp"))
                    .isInstanceOf(ConcurrentIdempotentRequestException.class);
        }
    }
}
