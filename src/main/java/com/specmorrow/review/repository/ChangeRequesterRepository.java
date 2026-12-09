package com.specmorrow.review.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.specmorrow.project.entity.Project;
import com.specmorrow.review.entity.ChangeRequester;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ChangeRequesterRepository extends JpaRepository<ChangeRequester, Long> {
    Optional<ChangeRequester> findByProjectAndChangeNameAndDeletedAtAfter(Project project, String changeName, Instant now);

    List<ChangeRequester> findAllByProjectAndRequesterIsNotNullAndDeletedAtAfterOrderByChangeNameAsc(Project project, Instant now);

    List<ChangeRequester> findAllByProjectAndDeletedAtAfter(Project project, Instant now);

    /**
     * The live change requests that live proposals of the project answer, lowest number first within a change, so the
     * first row of a change decides its derived requester (SP-RV-0052).
     */
    @Query("""
            select new com.specmorrow.review.repository.LinkedRequest(proposal.name, source.number, source.requestedBy)
            from ChangeProposal proposal join ChangeRequestThread source on source.id = proposal.threadId
            where proposal.project = :project and proposal.pullRequest is not null
              and source.kind = 'CHANGE_REQUEST' and source.deletedAt > :now
            order by proposal.name asc, source.number asc""")
    List<LinkedRequest> findLinkedRequests(@Param("project") Project project, @Param("now") Instant now);

    Optional<ChangeRequester> findByClaimId(Long claimId);
}
