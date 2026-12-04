package com.specmorrow.openspec.api;

import java.util.List;

import com.specmorrow.api.OpenSpecApi;
import com.specmorrow.dto.OpenSpecPriorSpecDto;
import com.specmorrow.dto.OpenSpecSnapshotDto;
import com.specmorrow.dto.OpenSpecSnapshotSummaryDto;
import com.specmorrow.openspec.service.OpenSpecSnapshotMutationService;
import com.specmorrow.openspec.service.OpenSpecSnapshotQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequiredArgsConstructor
public class OpenSpecController implements OpenSpecApi {
    private final OpenSpecSnapshotQueryService queryService;
    private final OpenSpecSnapshotMutationService mutationService;

    @Override
    @PreAuthorize("isAuthenticated()")
    public List<OpenSpecSnapshotSummaryDto> listOpenSpecSnapshots(final String ref) {
        return queryService.list(ref, auth().getName());
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public OpenSpecSnapshotDto getOpenSpecSnapshot(final String ref, final String commitSha) {
        return queryService.get(ref, commitSha, auth().getName());
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public List<OpenSpecPriorSpecDto> getOpenSpecPriorSpecs(
            final String ref, final String commitSha, final String archive) {
        return queryService.priorSpecs(ref, commitSha, archive, auth().getName());
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public OpenSpecSnapshotSummaryDto syncOpenSpecSnapshot(final String ref, final String idempotencyKey) {
        return mutationService.sync(ref, auth().getName(), admin(), idempotencyKey);
    }

    private boolean admin() {
        return auth().getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    private Authentication auth() {
        return SecurityContextHolder.getContext().getAuthentication();
    }
}
