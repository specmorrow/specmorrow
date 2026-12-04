package com.specmorrow.common.service;

import java.time.Duration;
import java.time.Instant;
import java.util.function.Predicate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.modulith.events.EventPublication;
import org.springframework.modulith.events.IncompleteEventPublications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("OutboxResubmitService")
class OutboxResubmitServiceTest {
    @Mock
    private IncompleteEventPublications publications;

    private OutboxResubmitService service() {
        return new OutboxResubmitService(publications);
    }

    @Nested
    @DisplayName("resubmitIncompletePublications")
    class ResubmitIncompletePublications {
        @Test
        @DisplayName("Should accept only old publications and cap a run at 100")
        void filtersAgeAndBudget() {
            // Arrange
            final EventPublication old = mock(EventPublication.class);
            final EventPublication recent = mock(EventPublication.class);
            when(old.getPublicationDate()).thenReturn(Instant.now().minus(Duration.ofMinutes(2)));
            when(recent.getPublicationDate()).thenReturn(Instant.now());
            final OutboxResubmitService service = service();

            // Act
            service.resubmitIncompletePublications();

            // Assert
            @SuppressWarnings("unchecked")
            final ArgumentCaptor<Predicate<EventPublication>> filter =
                    ArgumentCaptor.forClass(Predicate.class);
            verify(publications).resubmitIncompletePublications(filter.capture());
            final Predicate<EventPublication> predicate = filter.getValue();
            assertThat(predicate.test(recent)).isFalse();
            for (int i = 0; i < 100; i++) {
                assertThat(predicate.test(old)).isTrue();
            }
            assertThat(predicate.test(old)).isFalse();
        }

        @Test
        @DisplayName("Should skip one run after a failure")
        void skipsAfterFailure() {
            // Arrange
            doThrow(new IllegalStateException("listener failed"))
                    .when(publications)
                    .resubmitIncompletePublications(
                            ArgumentMatchers.<Predicate<EventPublication>>any());
            final OutboxResubmitService service = service();

            // Act
            service.resubmitIncompletePublications();
            service.resubmitIncompletePublications();

            // Assert
            verify(publications)
                    .resubmitIncompletePublications(
                            ArgumentMatchers.<Predicate<EventPublication>>any());
        }

        @Test
        @DisplayName("Should increase skipped runs after consecutive failures")
        void increasesBackoff() {
            // Arrange
            doThrow(new IllegalStateException("listener failed"))
                    .when(publications)
                    .resubmitIncompletePublications(
                            ArgumentMatchers.<Predicate<EventPublication>>any());
            final OutboxResubmitService service = service();

            // Act: first failure skips one run; second failure skips three.
            for (int i = 0; i < 6; i++) {
                service.resubmitIncompletePublications();
            }

            // Assert
            verify(publications, times(2))
                    .resubmitIncompletePublications(
                            ArgumentMatchers.<Predicate<EventPublication>>any());
        }

        @Test
        @DisplayName("Should reset backoff after a successful run")
        void resetsBackoffAfterSuccess() {
            // Arrange
            doThrow(new IllegalStateException("listener failed"))
                    .doNothing()
                    .when(publications)
                    .resubmitIncompletePublications(
                            ArgumentMatchers.<Predicate<EventPublication>>any());
            final OutboxResubmitService service = service();

            // Act
            service.resubmitIncompletePublications(); // failure
            service.resubmitIncompletePublications(); // skipped
            service.resubmitIncompletePublications(); // success
            service.resubmitIncompletePublications(); // immediate retry

            // Assert
            verify(publications, times(3))
                    .resubmitIncompletePublications(
                            ArgumentMatchers.<Predicate<EventPublication>>any());
        }
    }
}
