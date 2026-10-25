package com.specmorrow.review.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.specmorrow.project.entity.Project;
import com.specmorrow.review.entity.ChangeRequester;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ChangeRequesterRepository extends JpaRepository<ChangeRequester, Long> {
    Optional<ChangeRequester> findByProjectAndChangeNameAndDeletedAtAfter(Project project, String changeName, Instant now);

    List<ChangeRequester> findAllByProjectAndRequesterIsNotNullAndDeletedAtAfterOrderByChangeNameAsc(Project project, Instant now);

    List<ChangeRequester> findAllByProjectAndDeletedAtAfter(Project project, Instant now);

    Optional<ChangeRequester> findByClaimId(Long claimId);
}
