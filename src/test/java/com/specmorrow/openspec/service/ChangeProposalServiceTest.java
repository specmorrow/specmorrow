package com.specmorrow.openspec.service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.specmorrow.account.AccountDirectory;
import com.specmorrow.infra.configuration.github.GitHubChangeProposalWriteService;
import com.specmorrow.infra.configuration.github.GitHubClientException;
import com.specmorrow.openspec.entity.GitHubRepositoryBinding;
import com.specmorrow.openspec.exception.ChangeProposalException;
import com.specmorrow.openspec.exception.InvalidKnowledgeRequestException;
import com.specmorrow.openspec.repository.GitHubRepositoryBindingRepository;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.exception.ProjectNotFoundException;
import com.specmorrow.project.service.ProjectAccessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("ChangeProposalService")
class ChangeProposalServiceTest {
    private static final String SPEC = "## ADDED Requirements\n\n### Requirement: `MEM-1` Limit\n\nThe system SHALL limit.\n";
    private static final List<ChangeProposalService.ProposedFile> FILES = List.of(
            new ChangeProposalService.ProposedFile("proposal.md", "## Why\n\nBecause.\n"),
            new ChangeProposalService.ProposedFile("specs/mem/policy/spec.md", SPEC));

    @Mock
    private ProjectAccessService access;
    @Mock
    private ConflictCheckService conflicts;
    @Mock
    private GitHubRepositoryBindingRepository bindings;
    @Mock
    private ChangeProposalClaimService claims;
    @Mock
    private GitHubChangeProposalWriteService github;
    @Mock
    private AccountDirectory accounts;
    @Mock
    private ChangeRequestSource changeRequests;
    @Mock
    private Project project;
    @Mock
    private GitHubRepositoryBinding binding;
    private ChangeProposalService service;

    @BeforeEach
    void setUp() {
        service = new ChangeProposalService(access, conflicts, bindings, claims, github, accounts, changeRequests);
    }

    private void member() {
        when(access.requireAccess("p", "alice")).thenReturn(project);
        when(access.isMember(project, "alice")).thenReturn(true);
    }

    private void bound() {
        when(project.getId()).thenReturn(7L);
        when(bindings.findByProjectAndDeletedAtAfter(eq(project), any(Instant.class))).thenReturn(Optional.of(binding));
        when(binding.getRepositoryId()).thenReturn(1234L);
        lenient().when(binding.getOwner()).thenReturn("acme");
        lenient().when(binding.getRepository()).thenReturn("specs");
    }

    private static ConflictCheckService.Finding finding(final ConflictCheckService.Kind kind) {
        return new ConflictCheckService.Finding(kind, "mem/policy", "MEM-1", "evidence", kind == ConflictCheckService.Kind.CONCURRENT_CHANGE ? 9L : null, null);
    }

    @Nested
    @DisplayName("who may propose (SP-K-0014)")
    class Who {
        @Test
        @DisplayName("Should refuse an external reviewer and create nothing")
        void externalReviewer() {
            // Arrange
            when(access.requireAccess("p", "alice")).thenReturn(project);

            // Act / Assert
            assertThatThrownBy(() -> service.propose("p", "alice", true, "add-limits", FILES, null))
                    .isInstanceOf(ChangeProposalException.class).hasMessageContaining("Only the owner or a member");
            verifyNoInteractions(github, claims, conflicts);
        }

        @Test
        @DisplayName("Should refuse an administrator who is not a member")
        void administratorWithoutMembership() {
            // Arrange
            when(access.requireAccess("p", "alice")).thenReturn(project);
            when(access.isMember(project, "alice")).thenReturn(false);

            // Act / Assert
            assertThatThrownBy(() -> service.propose("p", "alice", false, "add-limits", FILES, null))
                    .isInstanceOf(ChangeProposalException.class);
            verifyNoInteractions(github, claims, conflicts);
        }

        @Test
        @DisplayName("Should give a caller without access the same error as for an unknown project")
        void nonMember() {
            // Arrange
            when(access.requireAccess("p", "alice")).thenThrow(new ProjectNotFoundException());

            // Act / Assert
            assertThatThrownBy(() -> service.propose("p", "alice", false, "add-limits", FILES, null))
                    .isInstanceOf(ProjectNotFoundException.class);
            verifyNoInteractions(github, claims, conflicts);
        }
    }

    @Nested
    @DisplayName("what may be proposed (SP-K-0017)")
    class What {
        @Test
        @DisplayName("Should reject a path that leaves the change folder")
        void outsideFolder() {
            // Arrange
            member();
            final List<ChangeProposalService.ProposedFile> files = List.of(
                    new ChangeProposalService.ProposedFile("proposal.md", "x"),
                    new ChangeProposalService.ProposedFile("../../.github/workflows/ci.yml", "x"));

            // Act / Assert
            assertThatThrownBy(() -> service.propose("p", "alice", false, "add-limits", files, null))
                    .isInstanceOf(InvalidKnowledgeRequestException.class);
            verifyNoInteractions(github, claims, conflicts);
        }

        @Test
        @DisplayName("Should reject files above 256 KB")
        void oversized() {
            // Arrange
            member();
            final List<ChangeProposalService.ProposedFile> files = List.of(
                    new ChangeProposalService.ProposedFile("proposal.md", "x".repeat(256 * 1024 + 1)),
                    new ChangeProposalService.ProposedFile("specs/mem/spec.md", SPEC));

            // Act / Assert
            assertThatThrownBy(() -> service.propose("p", "alice", false, "add-limits", files, null))
                    .isInstanceOf(InvalidKnowledgeRequestException.class).hasMessageContaining("256 KB");
            verifyNoInteractions(github, claims, conflicts);
        }

        @Test
        @DisplayName("Should reject a name that is not lowercase words joined by hyphens")
        void badName() {
            // Arrange
            member();

            // Act / Assert
            for (final String name : new String[] {"Add-Limits", "add_limits", "../x", "-x", "x-", "a--b", "", "a".repeat(65)}) {
                assertThatThrownBy(() -> service.propose("p", "alice", false, name, FILES, null))
                        .isInstanceOf(InvalidKnowledgeRequestException.class);
            }
            verifyNoInteractions(github, claims, conflicts);
        }

        @Test
        @DisplayName("Should reject a duplicate path and a missing proposal or delta spec")
        void incomplete() {
            // Arrange
            member();
            final ChangeProposalService.ProposedFile proposal = new ChangeProposalService.ProposedFile("proposal.md", "x");
            final ChangeProposalService.ProposedFile spec = new ChangeProposalService.ProposedFile("specs/mem/spec.md", SPEC);

            // Act / Assert
            assertThatThrownBy(() -> service.propose("p", "alice", false, "add-limits", List.of(proposal, proposal, spec), null))
                    .isInstanceOf(InvalidKnowledgeRequestException.class);
            assertThatThrownBy(() -> service.propose("p", "alice", false, "add-limits", List.of(spec), null))
                    .isInstanceOf(InvalidKnowledgeRequestException.class);
            assertThatThrownBy(() -> service.propose("p", "alice", false, "add-limits", List.of(proposal), null))
                    .isInstanceOf(InvalidKnowledgeRequestException.class);
            verifyNoInteractions(github, claims, conflicts);
        }
    }

    @Nested
    @DisplayName("propose (SP-K-0013, SP-K-0016)")
    class Propose {
        @Test
        @DisplayName("Should create nothing and list the finding when the check blocks")
        void blocked() {
            // Arrange
            member();
            when(conflicts.checkDraft(eq("p"), eq("alice"), any())).thenReturn(new ConflictCheckService.Result("abc",
                    List.of(finding(ConflictCheckService.Kind.UNKNOWN_TARGET), finding(ConflictCheckService.Kind.CONCURRENT_CHANGE))));

            // Act
            final ChangeProposalService.Result result = service.propose("p", "alice", false, "add-limits", FILES, null);

            // Assert
            assertThat(result.status()).isEqualTo(ChangeProposalService.Status.BLOCKED);
            assertThat(result.findings()).extracting(ConflictCheckService.Finding::kind).containsExactly(ConflictCheckService.Kind.UNKNOWN_TARGET);
            verifyNoInteractions(github, claims);
        }

        @Test
        @DisplayName("Should open the pull request, name the requester and carry advisory findings")
        void opens() {
            // Arrange
            member();
            bound();
            when(conflicts.checkDraft(eq("p"), eq("alice"), any())).thenReturn(new ConflictCheckService.Result("abc",
                    List.of(finding(ConflictCheckService.Kind.CONCURRENT_CHANGE))));
            when(claims.claim(eq(7L), eq(1234L), eq("add-limits"), anyString(), eq("alice"), any()))
                    .thenReturn(new ChangeProposalClaimService.Claim(ChangeProposalClaimService.Status.CLAIMED, 55L, null));
            when(accounts.nameOrSubject("alice")).thenReturn("Alice Example");
            when(github.open(any())).thenReturn(new GitHubChangeProposalWriteService.Result(
                    GitHubChangeProposalWriteService.Status.OPENED, 12L, "https://github.com/acme/specs/pull/12"));

            // Act
            final ChangeProposalService.Result result = service.propose("p", "alice", false, "add-limits", FILES, null);

            // Assert
            assertThat(result.status()).isEqualTo(ChangeProposalService.Status.OPENED);
            assertThat(result.pullRequest()).isEqualTo(12L);
            assertThat(result.findings()).hasSize(1);
            final ArgumentCaptor<GitHubChangeProposalWriteService.Request> request = ArgumentCaptor.forClass(GitHubChangeProposalWriteService.Request.class);
            verify(github).open(request.capture());
            assertThat(request.getValue().body()).contains("Alice Example").contains("CONCURRENT_CHANGE").contains("#9")
                    .doesNotContain("alice");
            assertThat(request.getValue().files()).containsOnlyKeys("proposal.md", "specs/mem/policy/spec.md");
            verify(claims).opened(55L, 12L);
        }

        @Test
        @DisplayName("Should not leak the subject when the account name cannot be resolved")
        void unresolvedName() {
            // Arrange
            member();
            bound();
            when(conflicts.checkDraft(eq("p"), eq("alice"), any())).thenReturn(new ConflictCheckService.Result("abc", List.of()));
            when(claims.claim(anyLong(), anyLong(), anyString(), anyString(), anyString(), any()))
                    .thenReturn(new ChangeProposalClaimService.Claim(ChangeProposalClaimService.Status.CLAIMED, 55L, null));
            when(accounts.nameOrSubject("alice")).thenReturn("alice");
            when(github.open(any())).thenReturn(new GitHubChangeProposalWriteService.Result(
                    GitHubChangeProposalWriteService.Status.OPENED, 12L, "u"));

            // Act
            service.propose("p", "alice", false, "add-limits", FILES, null);

            // Assert
            final ArgumentCaptor<GitHubChangeProposalWriteService.Request> request = ArgumentCaptor.forClass(GitHubChangeProposalWriteService.Request.class);
            verify(github).open(request.capture());
            assertThat(request.getValue().body()).contains("a project member").doesNotContain("alice");
        }

        @Test
        @DisplayName("Should return the existing pull request on a repeat without calling GitHub")
        void repeat() {
            // Arrange
            member();
            bound();
            when(conflicts.checkDraft(eq("p"), eq("alice"), any())).thenReturn(new ConflictCheckService.Result("abc", List.of()));
            when(claims.claim(anyLong(), anyLong(), anyString(), anyString(), anyString(), any()))
                    .thenReturn(new ChangeProposalClaimService.Claim(ChangeProposalClaimService.Status.EXISTING, null, 12L));

            // Act
            final ChangeProposalService.Result result = service.propose("p", "alice", false, "add-limits", FILES, null);

            // Assert
            assertThat(result.status()).isEqualTo(ChangeProposalService.Status.EXISTING);
            assertThat(result.pullRequest()).isEqualTo(12L);
            verifyNoInteractions(github);
        }

        @Test
        @DisplayName("Should name the pull request that already uses the change name")
        void nameInUse() {
            // Arrange
            member();
            bound();
            when(conflicts.checkDraft(eq("p"), eq("alice"), any())).thenReturn(new ConflictCheckService.Result("abc", List.of()));
            when(claims.claim(anyLong(), anyLong(), anyString(), anyString(), anyString(), any()))
                    .thenReturn(new ChangeProposalClaimService.Claim(ChangeProposalClaimService.Status.NAME_IN_USE, null, 12L));

            // Act / Assert
            assertThatThrownBy(() -> service.propose("p", "alice", false, "add-limits", FILES, null))
                    .isInstanceOf(ChangeProposalException.class).hasMessageContaining("#12");
            verifyNoInteractions(github);
        }

        @Test
        @DisplayName("Should report a missing App permission as a connection problem and free the claim")
        void notPermitted() {
            // Arrange
            member();
            bound();
            when(conflicts.checkDraft(eq("p"), eq("alice"), any())).thenReturn(new ConflictCheckService.Result("abc", List.of()));
            when(claims.claim(anyLong(), anyLong(), anyString(), anyString(), anyString(), any()))
                    .thenReturn(new ChangeProposalClaimService.Claim(ChangeProposalClaimService.Status.CLAIMED, 55L, null));
            when(github.open(any())).thenReturn(new GitHubChangeProposalWriteService.Result(
                    GitHubChangeProposalWriteService.Status.NOT_PERMITTED, 0, null));

            // Act / Assert
            assertThatThrownBy(() -> service.propose("p", "alice", false, "add-limits", FILES, null))
                    .isInstanceOf(ChangeProposalException.class).hasMessageContaining("not set up for proposals");
            verify(claims).release(55L);
            verify(claims, never()).opened(anyLong(), anyLong());
        }

        @Test
        @DisplayName("Should free the claim and say it can be sent again when GitHub fails")
        void githubFails() {
            // Arrange
            member();
            bound();
            when(conflicts.checkDraft(eq("p"), eq("alice"), any())).thenReturn(new ConflictCheckService.Result("abc", List.of()));
            when(claims.claim(anyLong(), anyLong(), anyString(), anyString(), anyString(), any()))
                    .thenReturn(new ChangeProposalClaimService.Claim(ChangeProposalClaimService.Status.CLAIMED, 55L, null));
            when(github.open(any())).thenThrow(new GitHubClientException(422));

            // Act / Assert
            assertThatThrownBy(() -> service.propose("p", "alice", false, "add-limits", FILES, null))
                    .isInstanceOf(ChangeProposalException.class).hasMessageContaining("send the proposal again");
            verify(claims).release(55L);
        }
    }

    @Nested
    @DisplayName("clarifications (SP-K-0024)")
    class Clarifications {
        private void ready() {
            member();
            bound();
            when(conflicts.checkDraft(eq("p"), eq("alice"), any())).thenReturn(new ConflictCheckService.Result("abc", List.of()));
            when(changeRequests.openThread(project, 1)).thenReturn(Optional.of(5L));
            when(claims.claim(eq(7L), eq(1234L), eq("add-limits"), anyString(), eq("alice"), eq(5L)))
                    .thenReturn(new ChangeProposalClaimService.Claim(ChangeProposalClaimService.Status.CLAIMED, 55L, null));
            when(github.open(any())).thenReturn(new GitHubChangeProposalWriteService.Result(GitHubChangeProposalWriteService.Status.OPENED, 12L, "u"));
        }

        @Test
        @DisplayName("Should reply on the change request with the questions and answers before the pull request opens")
        void repliesBeforeOpening() {
            // Arrange
            ready();
            final List<ChangeProposalService.Clarification> clarifications = List.of(new ChangeProposalService.Clarification(" Per member? ", " Yes "));
            // Act
            service.propose("p", "alice", false, "add-limits", FILES, "cr-1", clarifications);
            // Assert
            final org.mockito.InOrder order = org.mockito.Mockito.inOrder(changeRequests, github);
            order.verify(changeRequests).addReply(project, "alice", 1, "Questions and answers from preparing the proposal:\n\nQ: Per member?\nA: Yes");
            order.verify(github).open(any());
        }

        @Test
        @DisplayName("Should drop the questions and answers when the proposal answers no change request")
        void droppedWithoutChangeRequest() {
            // Arrange
            member();
            bound();
            when(conflicts.checkDraft(eq("p"), eq("alice"), any())).thenReturn(new ConflictCheckService.Result("abc", List.of()));
            when(claims.claim(eq(7L), eq(1234L), eq("add-limits"), anyString(), eq("alice"), org.mockito.ArgumentMatchers.isNull()))
                    .thenReturn(new ChangeProposalClaimService.Claim(ChangeProposalClaimService.Status.CLAIMED, 55L, null));
            when(github.open(any())).thenReturn(new GitHubChangeProposalWriteService.Result(GitHubChangeProposalWriteService.Status.OPENED, 12L, "u"));
            // Act
            service.propose("p", "alice", false, "add-limits", FILES, null, List.of(new ChangeProposalService.Clarification("Q", "A")));
            // Assert
            verify(changeRequests, never()).addReply(any(), anyString(), org.mockito.ArgumentMatchers.anyInt(), anyString());
        }

        @Test
        @DisplayName("Should refuse a clarification without an answer before claiming or sending anything")
        void refusesBlankAnswer() {
            // Arrange
            member();
            // Act / Assert
            assertThatThrownBy(() -> service.propose("p", "alice", false, "add-limits", FILES, "cr-1",
                    List.of(new ChangeProposalService.Clarification("Q", " "))))
                    .isInstanceOf(InvalidKnowledgeRequestException.class);
            verifyNoInteractions(claims, github);
        }
    }

    @Nested
    @DisplayName("answering a change request (SP-K-0022)")
    class ForChangeRequest {
        private void clear() {
            member();
            when(conflicts.checkDraft(eq("p"), eq("alice"), any())).thenReturn(new ConflictCheckService.Result("abc", List.of()));
        }

        @Test
        @DisplayName("Should name the change request in the description and claim with its thread when the number is usable")
        void linksThread() {
            // Arrange
            clear();
            bound();
            when(changeRequests.openThread(project, 1)).thenReturn(Optional.of(5L));
            when(claims.claim(eq(7L), eq(1234L), eq("add-limits"), anyString(), eq("alice"), eq(5L)))
                    .thenReturn(new ChangeProposalClaimService.Claim(ChangeProposalClaimService.Status.CLAIMED, 55L, null));
            when(github.open(any())).thenReturn(new GitHubChangeProposalWriteService.Result(GitHubChangeProposalWriteService.Status.OPENED, 12L, "u"));

            // Act
            service.propose("p", "alice", false, "add-limits", FILES, "cr-1");

            // Assert
            final ArgumentCaptor<GitHubChangeProposalWriteService.Request> request = ArgumentCaptor.forClass(GitHubChangeProposalWriteService.Request.class);
            verify(github).open(request.capture());
            assertThat(request.getValue().body()).contains("Answers change request CR-0001.");
        }

        @Test
        @DisplayName("Should give the same files a different claim hash per change request, whatever way its number is written, and another without one")
        void hashCountsTheNumber() {
            // Arrange
            clear();
            bound();
            when(changeRequests.openThread(project, 1)).thenReturn(Optional.of(5L));
            when(changeRequests.openThread(project, 2)).thenReturn(Optional.of(6L));
            when(claims.claim(anyLong(), anyLong(), anyString(), anyString(), anyString(), any()))
                    .thenReturn(new ChangeProposalClaimService.Claim(ChangeProposalClaimService.Status.EXISTING, null, 12L));

            // Act
            service.propose("p", "alice", false, "add-limits", FILES, null);
            service.propose("p", "alice", false, "add-limits", FILES, "CR-0001");
            service.propose("p", "alice", false, "add-limits", FILES, "CR-0002");
            service.propose("p", "alice", false, "add-limits", FILES, "1");

            // Assert
            final ArgumentCaptor<String> hashes = ArgumentCaptor.forClass(String.class);
            verify(claims, org.mockito.Mockito.times(4)).claim(anyLong(), anyLong(), anyString(), hashes.capture(), anyString(), any());
            final List<String> all = hashes.getAllValues();
            assertThat(all.get(1)).isEqualTo(all.get(3));
            assertThat(java.util.Set.of(all.get(0), all.get(1), all.get(2))).hasSize(3);
        }

        @Test
        @DisplayName("Should give the unknown-project error and send nothing when the number is unknown, not open or not a number")
        void unusable() {
            // Arrange
            member();
            when(changeRequests.openThread(project, 99)).thenReturn(Optional.empty());

            // Act / Assert
            assertThatThrownBy(() -> service.propose("p", "alice", false, "add-limits", FILES, "CR-0099")).isInstanceOf(ProjectNotFoundException.class);
            assertThatThrownBy(() -> service.propose("p", "alice", false, "add-limits", FILES, "not a number")).isInstanceOf(ProjectNotFoundException.class);
            verifyNoInteractions(github, claims, conflicts);
        }
    }

    @Test
    @DisplayName("Should give identical content the same claim hash whatever the file order")
    void hashIgnoresOrder() {
        // Arrange
        member();
        bound();
        when(conflicts.checkDraft(eq("p"), eq("alice"), any())).thenReturn(new ConflictCheckService.Result("abc", List.of()));
        when(claims.claim(anyLong(), anyLong(), anyString(), anyString(), anyString(), any()))
                .thenReturn(new ChangeProposalClaimService.Claim(ChangeProposalClaimService.Status.EXISTING, null, 12L));

        // Act
        service.propose("p", "alice", false, "add-limits", FILES, null);
        service.propose("p", "alice", false, "add-limits", List.of(FILES.get(1), FILES.get(0)), null);

        // Assert
        final ArgumentCaptor<String> hashes = ArgumentCaptor.forClass(String.class);
        verify(claims, org.mockito.Mockito.times(2)).claim(anyLong(), anyLong(), anyString(), hashes.capture(), anyString(), any());
        assertThat(hashes.getAllValues().get(0)).isEqualTo(hashes.getAllValues().get(1));
    }
}
