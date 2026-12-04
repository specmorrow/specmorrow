package com.specmorrow.openspec.api;

import com.specmorrow.api.OpenSpecPullRequestApi;
import com.specmorrow.dto.ChangePullRequestCollectionDto;
import com.specmorrow.dto.ChangePullRequestsFilter;
import com.specmorrow.openspec.service.PullRequestMutationService;
import com.specmorrow.openspec.service.PullRequestQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequiredArgsConstructor
public class OpenSpecPullRequestController implements OpenSpecPullRequestApi {
    private final PullRequestQueryService queryService;
    private final PullRequestMutationService mutationService;

    @Override
    @PreAuthorize("isAuthenticated()")
    public ChangePullRequestCollectionDto listOpenSpecChangePullRequests(final String ref, final ChangePullRequestsFilter filter) {
        return queryService.list(ref, auth().getName(), filter, externalReviewer());
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public ChangePullRequestCollectionDto syncOpenSpecChangePullRequests(final String ref, final String idempotencyKey) {
        return mutationService.sync(ref, auth().getName(), idempotencyKey, externalReviewer());
    }

    private boolean externalReviewer() {
        return auth().getAuthorities().stream().anyMatch(role -> "ROLE_EXTERNAL_REVIEWER".equals(role.getAuthority()));
    }

    private Authentication auth() {
        return SecurityContextHolder.getContext().getAuthentication();
    }
}
