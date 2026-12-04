package com.specmorrow.openspec.service;

import java.time.Duration;
import java.util.List;

import com.specmorrow.openspec.entity.GitHubRepositoryBinding;
import com.specmorrow.openspec.entity.PullRequestSweepCursor;
import com.specmorrow.openspec.repository.GitHubRepositoryBindingRepository;
import com.specmorrow.openspec.repository.PullRequestSweepCursorRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@DisplayName("PullRequestSweepService")
class PullRequestSweepServiceTest {
    private GitHubRepositoryBinding binding(final long id) {
        final GitHubRepositoryBinding binding = new GitHubRepositoryBinding(null, "app", 1, 1234, "acme", "specs", "main");
        ReflectionTestUtils.setField(binding, "id", id);
        return binding;
    }

    @Nested
    @DisplayName("sweep")
    class Sweep {
        @Test
        @DisplayName("Should resume after the saved cursor and continue after one project fails")
        void resumesAndIsolatesFailures() {
            // Arrange
            final GitHubRepositoryBindingRepository bindings = mock(GitHubRepositoryBindingRepository.class);
            final PullRequestSweepCursorRepository cursors = mock(PullRequestSweepCursorRepository.class);
            final PullRequestMutationService sync = mock(PullRequestMutationService.class);
            final PullRequestSweepCursor cursor = new PullRequestSweepCursor(2L);
            final GitHubRepositoryBinding first = binding(1);
            final GitHubRepositoryBinding second = binding(2);
            final GitHubRepositoryBinding third = binding(3);
            when(cursors.findFirstByDeletedAtAfterOrderByIdAsc(any())).thenReturn(java.util.Optional.of(cursor));
            when(cursors.save(any())).thenAnswer(call -> call.getArgument(0));
            when(bindings.findAllByDeletedAtAfterOrderByIdAsc(any())).thenReturn(List.of(first, second, third));
            doThrow(new IllegalStateException("downstream failure")).when(sync).synchronize(eq(third), any(), any(), any());
            // Act
            new PullRequestSweepService(bindings, cursors, sync).sweep(Duration.ofSeconds(10));
            // Assert
            final org.mockito.InOrder order = inOrder(sync);
            order.verify(sync).synchronize(eq(third), eq("specmorrow"), eq(null), any());
            order.verify(sync).synchronize(eq(first), eq("specmorrow"), eq(null), any());
            order.verify(sync).synchronize(eq(second), eq("specmorrow"), eq(null), any());
            assertThat(cursor.getLastBindingId()).isEqualTo(2);
        }

        @Test
        @DisplayName("Should start no project once the sweep budget has expired")
        void expiredBudget() {
            // Arrange
            final GitHubRepositoryBindingRepository bindings = mock(GitHubRepositoryBindingRepository.class);
            final PullRequestSweepCursorRepository cursors = mock(PullRequestSweepCursorRepository.class);
            final PullRequestMutationService sync = mock(PullRequestMutationService.class);
            when(cursors.findFirstByDeletedAtAfterOrderByIdAsc(any())).thenReturn(java.util.Optional.of(new PullRequestSweepCursor(0L)));
            when(bindings.findAllByDeletedAtAfterOrderByIdAsc(any())).thenReturn(List.of(binding(1)));
            // Act
            new PullRequestSweepService(bindings, cursors, sync).sweep(Duration.ZERO);
            // Assert
            verifyNoInteractions(sync);
        }
    }
}
