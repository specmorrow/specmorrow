package com.specmorrow.openspec.service;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import com.specmorrow.dto.ChangePullRequestDto;
import com.specmorrow.infra.configuration.github.GitHubClientException;
import com.specmorrow.infra.configuration.github.GitHubFeignClient;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import com.specmorrow.infra.configuration.github.GitHubOutboundCallService;
import com.specmorrow.infra.configuration.github.GitSourceCache;
import com.specmorrow.openspec.entity.GitHubRepositoryBinding;
import com.specmorrow.openspec.exception.InvalidOpenSpecImportException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("PullRequestImportService")
class PullRequestImportServiceTest {
    @Mock GitHubFeignClient client;
    @Mock GitHubInstallationTokenService tokens;
    @Mock GitHubOutboundCallService outbound;
    @Mock OpenSpecImportService importer;
    @Mock GitSourceCache cache;
    @Mock GitSourceCache.Reader reader;
    final com.specmorrow.openspec.mapper.PullRequestMapper mapper = org.mapstruct.factory.Mappers.getMapper(com.specmorrow.openspec.mapper.PullRequestMapper.class);
    PullRequestImportService service;
    GitHubRepositoryBinding binding;
    static final String SHA = "a".repeat(40);

    private Map<String, Object> pr(final long number) {
        return Map.of("number", number, "title", "Change", "html_url", "https://github.com/acme/specs/pull/" + number,
                "draft", true, "state", "open", "updated_at", "2026-10-16T00:00:00Z",
                "head", Map.of("sha", SHA, "ref", "work", "repo", Map.of("id", 1234L, "name", "specs", "owner", Map.of("login", "acme"))),
                "base", Map.of("ref", "release"));
    }

    @BeforeEach
    void setup() {
        service = new PullRequestImportService(client, tokens, outbound, importer, cache, mapper);
        binding = new GitHubRepositoryBinding(null, "app", 123, 1234, "acme", "specs", "main");
        when(tokens.token(org.mockito.ArgumentMatchers.eq("app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("token");
        when(outbound.execute(any())).thenAnswer(call -> ((Supplier<?>) call.getArgument(0)).get());
        when(client.listPullRequestFiles(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyLong(), anyInt(), anyInt()))
                .thenReturn(List.of(Map.of("filename", "openspec/changes/demo/proposal.md")));
        when(client.getPullRequest(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyLong()))
                .thenAnswer(call -> pr(call.getArgument(6)));
        when(cache.read(any(), any())).thenAnswer(call -> ((java.util.function.Function<GitSourceCache.Reader, ?>) call.getArgument(1)).apply(reader));
        when(reader.fetched(anyString())).thenReturn(java.util.Optional.of(SHA));
        when(importer.read(any(), anyString(), any(), any(), anyBoolean()))
                .thenReturn(List.of(new OpenSpecImportService.ImportedFile("changes/demo/proposal.md", "Proposal", "hash", false)));
    }

    @Nested
    @DisplayName("fetch")
    class Fetch {
        @Test
        @DisplayName("Should exhaust PR pages and retain draft and non-default target metadata")
        void paginates() {
            // Arrange
            final List<Map<String, Object>> first = IntStream.rangeClosed(1, 100).mapToObj(number -> pr(number)).toList();
            when(client.listPullRequests(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyInt(), anyInt()))
                    .thenReturn(first, List.of(pr(101)));
            // Act
            final List<ChangePullRequestDto> result = service.fetch(binding, List.of(), () -> { });
            // Assert
            assertThat(result).hasSize(101);
            assertThat(result.getLast().getNumber()).isEqualTo(101);
            assertThat(result.getLast().getDraft()).isTrue();
            assertThat(result.getLast().getBaseRef()).isEqualTo("release");
            verify(cache, times(1)).fetch(any(), argThat(refs -> refs.size() == 101
                    && refs.contains("refs/pull/101/head")));
        }

        @Test
        @DisplayName("Should mark a PR whose fetched head differs from its metadata SHA, without reading it")
        void rejectsMismatchedFetchedHead() {
            // Arrange
            when(client.listPullRequests(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyInt(), anyInt()))
                    .thenReturn(List.of(pr(1)));
            when(reader.fetched("refs/pull/1/head")).thenReturn(java.util.Optional.of("b".repeat(40)));
            // Act
            final List<ChangePullRequestDto> result = service.fetch(binding, List.of(), () -> { });
            // Assert
            assertThat(result).singleElement().satisfies(pr -> {
                assertThat(pr.getError()).contains("changed during discovery");
                assertThat(pr.getFiles()).isEmpty();
            });
            verify(importer, never()).read(any(), anyString(), any(), any(), anyBoolean());
        }

        @Test
        @DisplayName("Should fetch heads one by one when the batch fails, and mark only the PR whose head is missing")
        void failsOnInaccessibleHead() {
            // Arrange
            when(client.listPullRequests(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyInt(), anyInt()))
                    .thenReturn(List.of(pr(1), pr(2)));
            org.mockito.Mockito.doThrow(new GitHubClientException(404)).when(cache)
                    .fetch(any(), argThat(refs -> refs != null && refs.contains("refs/pull/1/head")));
            // Act
            final List<ChangePullRequestDto> result = service.fetch(binding, List.of(), () -> { });
            // Assert
            assertThat(result).extracting(ChangePullRequestDto::getNumber, ChangePullRequestDto::getError)
                    .containsExactlyInAnyOrder(
                            org.assertj.core.groups.Tuple.tuple(1L, "GitHub could not read this PR or its head (HTTP 404)."),
                            org.assertj.core.groups.Tuple.tuple(2L, null));
        }

        @Test
        @DisplayName("Should keep a PR's last saved version with the error when it fails again")
        void keepsSavedVersionOnFailure() {
            // Arrange
            when(client.listPullRequests(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyInt(), anyInt()))
                    .thenReturn(List.of(pr(1)));
            when(reader.fetched("refs/pull/1/head")).thenReturn(java.util.Optional.of("b".repeat(40)));
            final ChangePullRequestDto saved = service.fetch(binding, List.of(), () -> { }).getFirst().toBuilder()
                    .error(null).files(List.of(new com.specmorrow.dto.OpenSpecSnapshotFileDto())).build();
            // Act
            final List<ChangePullRequestDto> result = service.fetch(binding, List.of(saved), () -> { });
            // Assert
            assertThat(result).singleElement().satisfies(pr -> {
                assertThat(pr.getFiles()).hasSize(1);
                assertThat(pr.getError()).contains("changed during discovery");
            });
        }

        @Test
        @DisplayName("Should end the whole sync when the time budget runs out while a PR fails")
        void budgetEndsSync() {
            // Arrange
            when(client.listPullRequests(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyInt(), anyInt()))
                    .thenReturn(List.of(pr(1)));
            when(client.listPullRequestFiles(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyLong(), anyInt(), anyInt()))
                    .thenThrow(new InvalidOpenSpecImportException("PR discovery exceeded its time budget; retry synchronization"));
            final java.util.concurrent.atomic.AtomicInteger checks = new java.util.concurrent.atomic.AtomicInteger();
            final Runnable deadline = () -> {
                if (checks.incrementAndGet() > 3) {
                    throw new InvalidOpenSpecImportException("PR discovery exceeded its time budget; retry synchronization");
                }
            };
            // Act / Assert
            assertThatThrownBy(() -> service.fetch(binding, List.of(), deadline)).isInstanceOf(InvalidOpenSpecImportException.class);
        }

        @Test
        @DisplayName("Should not request a PR whose closed state is already recorded")
        void settledPrIsNotRequested() {
            // Arrange
            when(client.listPullRequests(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyInt(), anyInt()))
                    .thenReturn(List.of());
            final ChangePullRequestDto closed = new ChangePullRequestDto().number(30L).headSha(SHA)
                    .state(ChangePullRequestDto.StateEnum.CLOSED).files(List.of());
            // Act
            final List<ChangePullRequestDto> result = service.fetch(binding, List.of(closed), () -> { });
            // Assert
            assertThat(result).containsExactly(closed);
            verify(client, never()).getPullRequest(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyLong());
        }

        @Test
        @DisplayName("Should select surviving renamed directories and include touched archives and exclude inherited content")
        void selectsDirectories() {
            // Arrange
            when(client.listPullRequests(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyInt(), anyInt()))
                    .thenReturn(List.of(pr(1)));
            when(client.listPullRequestFiles(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyLong(), anyInt(), anyInt()))
                    .thenReturn(List.of(Map.of("filename", "changes/new/proposal.md", "previous_filename", "openspec/changes/old/proposal.md"),
                            Map.of("filename", "openspec/changes/archive/archived/proposal.md")));
            when(importer.read(any(), anyString(), any(), any(), anyBoolean()))
                    .thenAnswer(call -> {
                        final java.util.function.Predicate<String> selected = call.getArgument(2);
                        assertThat(selected.test("changes/new/design.md")).isTrue();
                        assertThat(selected.test("changes/old/proposal.md")).isTrue();
                        assertThat(selected.test("changes/unrelated/proposal.md")).isFalse();
                        assertThat(selected.test("changes/archive/archived/proposal.md")).isTrue();
                        return List.of();
                    });
            // Act
            final List<ChangePullRequestDto> result = service.fetch(binding, List.of(), () -> { });
            // Assert
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("Should mark a PR whose head changed instead of combining commits")
        void rejectsChangedHead() {
            // Arrange
            when(client.listPullRequests(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyInt(), anyInt()))
                    .thenReturn(List.of(pr(1)));
            final Map<String, Object> changed = new java.util.HashMap<>(pr(1));
            changed.put("head", Map.of("sha", "b".repeat(40)));
            when(client.getPullRequest(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyLong())).thenReturn(changed);
            // Act
            final List<ChangePullRequestDto> result = service.fetch(binding, List.of(), () -> { });
            // Assert
            assertThat(result).singleElement().satisfies(pr -> assertThat(pr.getError()).contains("changed during discovery"));
        }

        @Test
        @DisplayName("Should mark a PR at GitHub's changed-file cap and still publish the other PRs")
        void rejectsCappedFiles() {
            // Arrange
            when(client.listPullRequests(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyInt(), anyInt()))
                    .thenReturn(List.of(pr(80), pr(42)));
            when(client.listPullRequestFiles(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), org.mockito.ArgumentMatchers.eq(80L), anyInt(), anyInt()))
                    .thenReturn(java.util.Collections.nCopies(100, Map.of("filename", "changes/demo/proposal.md")));
            // Act
            final List<ChangePullRequestDto> result = service.fetch(binding, List.of(), () -> { });
            // Assert
            assertThat(result).filteredOn(pr -> pr.getNumber() == 80L).singleElement()
                    .satisfies(pr -> assertThat(pr.getError()).contains("changed-file limit"));
            assertThat(result).filteredOn(pr -> pr.getNumber() == 42L).singleElement()
                    .satisfies(pr -> {
                        assertThat(pr.getError()).isNull();
                        assertThat(pr.getFiles()).hasSize(1);
                    });
        }
    }
}
