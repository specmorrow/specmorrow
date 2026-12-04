package com.specmorrow.openspec.service;

import java.time.Instant;
import java.util.Optional;

import com.specmorrow.common.entity.DeletedReason;
import com.specmorrow.openspec.entity.GitHubRepositoryBinding;
import com.specmorrow.openspec.repository.GitHubRepositoryBindingRepository;
import com.specmorrow.project.entity.Project;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("GitHubConnectionProjectRemoval")
class GitHubConnectionProjectRemovalTest {
    private static final Instant AT = Instant.parse("2026-11-18T10:00:00Z");

    @Mock
    private GitHubRepositoryBindingRepository bindings;
    @InjectMocks
    private GitHubConnectionProjectRemoval removal;

    @Nested
    @DisplayName("projectRemoved")
    class ProjectRemoved {
        @Test
        @DisplayName("Should archive the active connection so sync, cache cleanup and approvals skip it")
        void archivesConnection() {
            // Arrange
            final Project project = new Project("Project", "owner");
            final GitHubRepositoryBinding binding = new GitHubRepositoryBinding(project, "app", 1, 2, "acme", "repo", "main");
            when(bindings.findByProjectAndDeletedAtAfter(project, AT)).thenReturn(Optional.of(binding));

            // Act
            removal.projectRemoved(project, AT);

            // Assert
            assertThat(binding.getDeletedAt()).isEqualTo(AT);
            assertThat(binding.getDeletedReason()).isEqualTo(DeletedReason.ARCHIVED);
        }

        @Test
        @DisplayName("Should do nothing for a project without a connection")
        void ignoresUnconnectedProject() {
            // Arrange
            final Project project = new Project("Project", "owner");
            when(bindings.findByProjectAndDeletedAtAfter(project, AT)).thenReturn(Optional.empty());

            // Act / Assert
            assertThatNoException().isThrownBy(() -> removal.projectRemoved(project, AT));
        }
    }
}
