package com.specmorrow.project.service;

import java.time.Instant;
import java.util.List;

import com.specmorrow.common.entity.DeletedReason;
import com.specmorrow.common.exception.IdempotencyKeyReusedException;
import com.specmorrow.common.fingerprint.ContentFingerprint;
import com.specmorrow.common.service.IdempotencyClaimService;
import com.specmorrow.common.service.IdempotencyClaimService.Claim;
import com.specmorrow.dto.AddProjectMemberRequest;
import com.specmorrow.dto.CreateProjectRequest;
import com.specmorrow.dto.ProjectDto;
import com.specmorrow.dto.ProjectMemberDto;
import com.specmorrow.dto.RemoveProjectMemberRequest;
import com.specmorrow.dto.UpdateProjectRequest;
import com.specmorrow.project.configuration.ProjectIdempotencyProperties;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.entity.ProjectMember;
import com.specmorrow.project.entity.ProjectOperationOutcome;
import com.specmorrow.project.exception.InvalidProjectMemberException;
import com.specmorrow.project.exception.InvalidProjectNameException;
import com.specmorrow.project.exception.ProjectNotFoundException;
import com.specmorrow.project.exception.ProjectOwnerRemovalException;
import com.specmorrow.project.mapper.ProjectMapper;
import com.specmorrow.project.repository.ProjectMemberRepository;
import com.specmorrow.project.repository.ProjectOperationOutcomeRepository;
import com.specmorrow.project.repository.ProjectRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@Transactional
@RequiredArgsConstructor
public class ProjectMutationService {
    private static final String REMOVE_OPERATION = "project:remove";

    private final ProjectRepository projects;
    private final ProjectMemberRepository members;
    private final ProjectAccessService access;
    private final ProjectMapper mapper;
    private final IdempotencyClaimService idempotencyClaims;
    private final ProjectOperationOutcomeRepository outcomes;
    private final ProjectIdempotencyProperties idempotencyProperties;
    private final JsonMapper jsonMapper;
    private final List<ProjectRemovalListener> listeners;

    @PreAuthorize("hasRole('ADMIN')")
    public ProjectDto create(
            final CreateProjectRequest request,
            final String ownerSubject,
            final String idempotencyKey) {
        // Project names are guessable free text, so keep their fingerprints keyed.
        // See openspec/specs/service-persistence/spec.md.
        final String fingerprint =
                idempotencyKey == null
                        ? null
                        : ContentFingerprint.hmacSha256Hex(
                                idempotencyProperties.getPepper(),
                                jsonMapper.writeValueAsString(request));
        final Claim claim = idempotencyClaims.claim(idempotencyKey, "project:create", fingerprint);
        if (claim.isReplay()) {
            final ProjectOperationOutcome outcome =
                    outcomes.findById(claim.claimedId()).orElseThrow(ProjectNotFoundException::new);
            if (!outcome.getProject().getOwnerSubject().equals(ownerSubject)) {
                throw new ProjectNotFoundException();
            }
            if (claim.contentMismatch()) {
                throw new IdempotencyKeyReusedException();
            }
            return mapper.toDto(outcome.getProject());
        }

        final String name = request == null ? null : request.getName();
        final String normalizedName = name == null ? "" : name.trim();
        if (normalizedName.isBlank() || normalizedName.length() > 255) {
            throw new InvalidProjectNameException();
        }
        final Project project = projects.saveAndFlush(new Project(normalizedName, ownerSubject));
        final ProjectMember owner = members.saveAndFlush(new ProjectMember(project, ownerSubject));
        if (claim.claimedId() != null) {
            outcomes.save(new ProjectOperationOutcome(claim.claimedId(), project, owner));
        }
        return mapper.toDto(project);
    }

    public ProjectDto update(
            final String internalRef,
            final UpdateProjectRequest request,
            final String subject,
            final boolean administrator) {
        final String name =
                request == null || request.getName() == null ? "" : request.getName().trim();
        if (name.isBlank() || name.length() > 255) {
            throw new InvalidProjectNameException();
        }
        final Project project =
                access.requireMembershipManager(internalRef, subject, administrator);
        project.rename(name);
        return mapper.toDto(project, true, access.isMember(project, subject));
    }

    public ProjectMemberDto addMember(
            final String internalRef,
            final AddProjectMemberRequest request,
            final String subject,
            final boolean administrator,
            final String idempotencyKey) {
        final Project project =
                access.requireMembershipManager(internalRef, subject, administrator);
        final String fingerprint =
                idempotencyKey == null
                        ? null
                        : ContentFingerprint.hmacSha256Hex(
                                idempotencyProperties.getPepper(),
                                jsonMapper.writeValueAsString(request));
        final Claim claim =
                idempotencyClaims.claim(idempotencyKey, "project:add-member", fingerprint);
        if (claim.isReplay()) {
            final ProjectOperationOutcome outcome =
                    outcomes.findById(claim.claimedId())
                            .filter(
                                    existing ->
                                            existing.getProject().getId().equals(project.getId()))
                            .orElseThrow(ProjectNotFoundException::new);
            if (claim.contentMismatch()) {
                throw new IdempotencyKeyReusedException();
            }
            if (outcome.getMember() == null) {
                throw new ProjectNotFoundException();
            }
            return mapper.toDto(outcome.getMember());
        }

        final String memberSubject =
                request == null || request.getSubject() == null ? "" : request.getSubject().trim();
        if (memberSubject.isBlank() || memberSubject.length() > 255) {
            throw new InvalidProjectMemberException();
        }
        final ProjectMember member =
                members.findByProjectAndSubjectAndDeletedAtAfter(
                                project, memberSubject, Instant.now())
                        .orElseGet(
                                () ->
                                        members.saveAndFlush(
                                                new ProjectMember(project, memberSubject)));
        if (claim.claimedId() != null) {
            outcomes.save(new ProjectOperationOutcome(claim.claimedId(), project, member));
        }
        return mapper.toDto(member);
    }

    public void removeMember(
            final String internalRef,
            final RemoveProjectMemberRequest request,
            final String subject,
            final boolean administrator,
            final String idempotencyKey) {
        final Project project =
                access.requireMembershipManager(internalRef, subject, administrator);
        // Waits for, and blocks, mention writes that check this project's membership.
        projects.lock(project);
        final String fingerprint =
                idempotencyKey == null
                        ? null
                        : ContentFingerprint.hmacSha256Hex(
                                idempotencyProperties.getPepper(),
                                jsonMapper.writeValueAsString(request));
        final Claim claim =
                idempotencyClaims.claim(idempotencyKey, "project:remove-member", fingerprint);
        if (claim.isReplay()) {
            final ProjectOperationOutcome outcome =
                    outcomes.findById(claim.claimedId())
                            .filter(
                                    existing ->
                                            existing.getProject().getId().equals(project.getId()))
                            .orElseThrow(ProjectNotFoundException::new);
            if (claim.contentMismatch()) {
                throw new IdempotencyKeyReusedException();
            }
            return;
        }

        final String memberSubject = request == null ? null : request.getSubject();
        if (project.getOwnerSubject().equals(memberSubject)) {
            throw new ProjectOwnerRemovalException();
        }
        final ProjectMember member =
                members.findByProjectAndSubjectAndDeletedAtAfter(
                                project, memberSubject, Instant.now())
                        .orElse(null);
        if (member != null) {
            member.delete(Instant.now(), DeletedReason.ARCHIVED);
        }
        if (claim.claimedId() != null) {
            outcomes.save(new ProjectOperationOutcome(claim.claimedId(), project, member));
        }
    }

    public void remove(final String internalRef, final String subject, final boolean administrator, final String idempotencyKey) {
        if (!administrator) {
            // Always throws: 403 for a member or owner, a non-disclosing 404 for everyone else.
            access.requireMembershipManager(internalRef, subject, false);
        }
        // Includes removed projects so a retried removal can still be replayed (SP-P-0004).
        final Project project = projects.findByInternalRef(internalRef).orElseThrow(ProjectNotFoundException::new);
        projects.lock(project);
        final Claim claim = idempotencyClaims.claim(idempotencyKey, REMOVE_OPERATION, idempotencyKey == null
                ? null : ContentFingerprint.hmacSha256Hex(idempotencyProperties.getPepper(), internalRef));
        if (claim.isReplay()) {
            outcomes.findById(claim.claimedId())
                    .filter(outcome -> outcome.getProject().getId().equals(project.getId()))
                    .orElseThrow(ProjectNotFoundException::new);
            if (claim.contentMismatch()) {
                throw new IdempotencyKeyReusedException();
            }
            return;
        }
        if (project.isDeleted()) {
            throw new ProjectNotFoundException();
        }
        final Instant now = Instant.now();
        project.delete(now, DeletedReason.ARCHIVED);
        members.findAllByProjectAndDeletedAtAfterOrderByCreatedAtAscSubjectAsc(project, now)
                .forEach(member -> member.delete(now, DeletedReason.ARCHIVED));
        listeners.forEach(listener -> listener.projectRemoved(project, now));
        if (claim.claimedId() != null) {
            outcomes.save(new ProjectOperationOutcome(claim.claimedId(), project, null));
        }
    }
}
