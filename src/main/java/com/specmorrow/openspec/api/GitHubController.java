package com.specmorrow.openspec.api;

import java.util.List;

import com.specmorrow.api.GitHubApi;
import com.specmorrow.dto.GitHubConnectionDto;
import com.specmorrow.dto.GitHubConnectionRequest;
import com.specmorrow.openspec.service.GitHubRepositoryBindingMutationService;
import com.specmorrow.openspec.service.GitHubRepositoryBindingQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequiredArgsConstructor
public class GitHubController implements GitHubApi {
    private final GitHubRepositoryBindingQueryService queryService;
    private final GitHubRepositoryBindingMutationService mutationService;

    @Override
    @PreAuthorize("isAuthenticated()")
    public GitHubConnectionDto getGitHubConnection(final String ref) {
        return queryService.get(ref, auth().getName());
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public List<String> listGitHubApps(final String ref) {
        return queryService.listApps(ref, auth().getName());
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public GitHubConnectionDto connectGitHubRepository(
            final String ref, final GitHubConnectionRequest request, final String idempotencyKey) {
        return mutationService.connect(ref, request, auth().getName(), admin(), idempotencyKey);
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public void disconnectGitHubRepository(final String ref, final String idempotencyKey) {
        mutationService.disconnect(ref, auth().getName(), admin(), idempotencyKey);
    }

    private boolean admin() {
        return auth().getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    private Authentication auth() {
        return SecurityContextHolder.getContext().getAuthentication();
    }
}
