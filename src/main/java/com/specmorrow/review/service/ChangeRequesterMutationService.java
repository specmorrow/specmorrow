package com.specmorrow.review.service;

import java.time.Instant;
import java.util.Set;
import java.util.regex.Pattern;

import com.specmorrow.common.exception.IdempotencyKeyReusedException;
import com.specmorrow.common.fingerprint.ContentFingerprint;
import com.specmorrow.common.service.IdempotencyClaimService;
import com.specmorrow.common.service.IdempotencyClaimService.Claim;
import com.specmorrow.dto.ChangeRequesterDto;
import com.specmorrow.dto.SetChangeRequesterRequest;
import com.specmorrow.infra.configuration.security.CallerRoles;
import com.specmorrow.project.configuration.ProjectIdempotencyProperties;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.exception.ProjectNotFoundException;
import com.specmorrow.project.repository.ProjectRepository;
import com.specmorrow.project.service.ProjectAccessService;
import com.specmorrow.review.entity.ChangeRequester;
import com.specmorrow.review.exception.ChangeRequestInvalidException;
import com.specmorrow.review.repository.ChangeRequesterRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Sets, replaces or clears who a change was requested by; see openspec/specs/review/spec.md (SP-RV-0052). */
@Service
@Transactional
@RequiredArgsConstructor
public class ChangeRequesterMutationService {
    static final String INVALID_CHANGE = "The change name is not a change folder name";
    static final String INVALID_REQUESTER = "The requester is not a member of this project";
    private static final Pattern CHANGE_NAME = Pattern.compile("[A-Za-z0-9._-]{1,255}");
    private final ProjectAccessService access;
    private final CallerRoles callerRoles;
    private final ProjectRepository projects;
    private final IdempotencyClaimService claims;
    private final ProjectIdempotencyProperties idempotencyProperties;
    private final JsonMapper json;
    private final ProjectMemberCheck members;
    private final ChangeRequesterRepository requesters;
    private final ChangeRequesterQueryService reads;

    public ChangeRequesterDto set(final String ref, final String subject, final SetChangeRequesterRequest request, final String idempotencyKey) {
        // Checked before the idempotency claim so an invalid request never consumes a key.
        final String change = request.getChange();
        if (!CHANGE_NAME.matcher(change).matches() || "archive".equals(change) || change.startsWith(".")) {
            throw new ChangeRequestInvalidException(INVALID_CHANGE);
        }
        // Only administrators assign requesters; members get 403 and others the unknown-project 404 (SP-RV-0052).
        final Project project = access.requireMembershipManager(ref, subject, callerRoles.isAdministrator());
        final String fingerprint = idempotencyKey == null ? null
                : ContentFingerprint.hmacSha256Hex(idempotencyProperties.getPepper(), json.writeValueAsString(request));
        final Claim claim = claims.claim(idempotencyKey, "review:change-requester", fingerprint);
        if (claim.isReplay()) {
            // ADR sp-013: scope first, so a key reused on another project or change is a 404 rather than a disclosing 409.
            final ChangeRequester replayed = requesters.findByClaimId(claim.claimedId())
                    .filter(row -> row.getProject().equals(project) && row.getChangeName().equals(change))
                    .orElseThrow(ProjectNotFoundException::new);
            if (claim.contentMismatch()) {
                throw new IdempotencyKeyReusedException();
            }
            return reads.dto(replayed);
        }
        final String requester = request.getRequester();
        if (requester != null) {
            members.enabledMembers(project, Set.of(requester), INVALID_REQUESTER);
        } else {
            // Members also lock when naming someone; clearing locks too, so two updates of one change cannot both insert a live row.
            projects.lock(project);
        }
        final Instant now = Instant.now();
        requesters.findByProjectAndChangeNameAndDeletedAtAfter(project, change, now).ifPresent(previous -> {
            previous.delete(now);
            // sp-046: flush so the soft-delete reaches the database before the insert below; Hibernate would run the insert first.
            requesters.saveAndFlush(previous);
        });
        final ChangeRequester saved = requesters.saveAndFlush(new ChangeRequester(project, change, requester, subject, claim.claimedId()));
        // Clearing returns the change to its linked change request's requester, if it has one (SP-RV-0052).
        return requester == null ? reads.derived(project, change).orElseGet(() -> reads.dto(saved)) : reads.dto(saved);
    }
}
