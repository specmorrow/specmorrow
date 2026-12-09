package com.specmorrow.infra.configuration.github;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("GitHubChangeProposalWriteService")
class GitHubChangeProposalWriteServiceTest {
    private static final GitHubChangeProposalWriteService.Request REQUEST = new GitHubChangeProposalWriteService.Request(
            "1", 37L, "acme", "specs", "main", "add-limits", Map.of("proposal.md", "why"), "docs(openspec): propose change add-limits", "body");

    @Mock
    private GitHubFeignClient client;
    @Mock
    private GitHubInstallationTokenService tokens;
    private GitHubChangeProposalWriteService service;

    @BeforeEach
    void setUp() {
        service = new GitHubChangeProposalWriteService(client, tokens, new GitHubOutboundCallService());
    }

    private void absentThenWritable() {
        when(tokens.token("1", 37L, "specs", GitHubInstallationTokenService.Purpose.PROPOSE_CHANGE)).thenReturn("t");
        when(client.getProposalBranch(anyString(), anyString(), anyString(), anyString(), eq("acme"), eq("specs"), eq("add-limits")))
                .thenThrow(new feign.FeignException.NotFound("", feign.Request.create(feign.Request.HttpMethod.GET, "u", Map.of(), null, null, null), null, null));
        when(client.getChangeFolder(anyString(), anyString(), anyString(), anyString(), eq("acme"), eq("specs"), eq("add-limits"), eq("main")))
                .thenThrow(new feign.FeignException.NotFound("", feign.Request.create(feign.Request.HttpMethod.GET, "u", Map.of(), null, null, null), null, null));
        when(client.listCommits(anyString(), anyString(), anyString(), anyString(), eq("acme"), eq("specs"), eq("main"), anyInt()))
                .thenReturn(List.of(Map.of("sha", "head")));
        when(client.getCommit(anyString(), anyString(), anyString(), anyString(), eq("acme"), eq("specs"), eq("head")))
                .thenReturn(Map.of("tree", Map.of("sha", "base")));
        when(client.createTree(anyString(), anyString(), anyString(), anyString(), eq("acme"), eq("specs"), anyMap())).thenReturn(Map.of("sha", "tree"));
        when(client.createCommit(anyString(), anyString(), anyString(), anyString(), eq("acme"), eq("specs"), anyMap())).thenReturn(Map.of("sha", "commit"));
    }

    @Test
    @DisplayName("Should add the files under the change folder only, on a new branch, and open the pull request")
    void opens() {
        // Arrange
        absentThenWritable();
        when(client.createPullRequest(anyString(), anyString(), anyString(), anyString(), eq("acme"), eq("specs"), anyMap()))
                .thenReturn(Map.of("number", 12, "html_url", "https://github.com/acme/specs/pull/12"));

        // Act
        final GitHubChangeProposalWriteService.Result result = service.open(REQUEST);

        // Assert
        assertThat(result).isEqualTo(new GitHubChangeProposalWriteService.Result(GitHubChangeProposalWriteService.Status.OPENED, 12L,
                "https://github.com/acme/specs/pull/12"));
        verify(client).createTree(anyString(), anyString(), anyString(), anyString(), eq("acme"), eq("specs"), eq(Map.of("base_tree", "base",
                "tree", List.of(Map.of("path", "openspec/changes/add-limits/proposal.md", "mode", "100644", "type", "blob", "content", "why")))));
        verify(client).createRef(anyString(), anyString(), anyString(), anyString(), eq("acme"), eq("specs"),
                eq(Map.of("ref", "refs/heads/specmorrow/add-limits", "sha", "commit")));
        verify(client, never()).deleteProposalBranch(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("Should delete its branch when the pull request cannot be opened")
    void cleansUp() {
        // Arrange
        absentThenWritable();
        when(client.createPullRequest(anyString(), anyString(), anyString(), anyString(), eq("acme"), eq("specs"), anyMap()))
                .thenThrow(new feign.FeignException.UnprocessableEntity("", feign.Request.create(feign.Request.HttpMethod.POST, "u", Map.of(), null, null, null), null, null));

        // Act / Assert
        assertThatThrownBy(() -> service.open(REQUEST)).isInstanceOf(GitHubClientException.class);
        verify(client).deleteProposalBranch(anyString(), anyString(), anyString(), anyString(), eq("acme"), eq("specs"), eq("add-limits"));
    }

    @Test
    @DisplayName("Should report the name in use without writing when the branch exists")
    void branchExists() {
        // Arrange
        when(tokens.token("1", 37L, "specs", GitHubInstallationTokenService.Purpose.PROPOSE_CHANGE)).thenReturn("t");
        when(client.getProposalBranch(anyString(), anyString(), anyString(), anyString(), eq("acme"), eq("specs"), eq("add-limits")))
                .thenReturn(Map.of("ref", "refs/heads/specmorrow/add-limits"));

        // Act
        final GitHubChangeProposalWriteService.Result result = service.open(REQUEST);

        // Assert
        assertThat(result.status()).isEqualTo(GitHubChangeProposalWriteService.Status.NAME_IN_USE);
        verify(client, never()).createTree(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), any());
    }

    @Test
    @DisplayName("Should report not permitted when the installation has not accepted the write permissions")
    void notPermitted() {
        // Arrange
        when(tokens.token("1", 37L, "specs", GitHubInstallationTokenService.Purpose.PROPOSE_CHANGE)).thenThrow(new GitHubClientException(422));

        // Act
        final GitHubChangeProposalWriteService.Result result = service.open(REQUEST);

        // Assert
        assertThat(result.status()).isEqualTo(GitHubChangeProposalWriteService.Status.NOT_PERMITTED);
    }
}
