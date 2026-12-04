package com.specmorrow.project.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.specmorrow.project.entity.Project;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.history.RevisionRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ProjectRepository
        extends JpaRepository<Project, Long>, RevisionRepository<Project, Long, Long> {
    Optional<Project> findByInternalRefAndDeletedAtAfter(String internalRef, Instant now);

    /** Includes removed projects; only removal replay may use it, every other read filters on deletion. */
    Optional<Project> findByInternalRef(String internalRef);

    List<Project> findAllByDeletedAtAfterOrderByCreatedAtDesc(Instant now);

    @Query(
            "select p from Project p where (p.ownerSubject = :subject or exists (select m.id from"
                + " ProjectMember m where m.project = p and m.subject = :subject and m.deletedAt >"
                + " :now) ) and p.deletedAt > :now order by p.createdAt desc")
    List<Project> findAccessibleTo(@Param("subject") String subject, @Param("now") Instant now);

    /** Serializes membership removal with writes that depend on membership, such as mentions (SP-C-0014). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Project p where p = :project")
    Project lock(@Param("project") Project project);
}
