package com.specmorrow.project.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.specmorrow.project.entity.Project;
import com.specmorrow.project.entity.ProjectMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.history.RevisionRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ProjectMemberRepository
        extends JpaRepository<ProjectMember, Long>, RevisionRepository<ProjectMember, Long, Long> {
    boolean existsByProjectAndSubjectAndDeletedAtAfter(
            Project project, String subject, Instant now);

    Optional<ProjectMember> findByProjectAndSubjectAndDeletedAtAfter(
            Project project, String subject, Instant now);

    List<ProjectMember> findAllByProjectAndDeletedAtAfterOrderByCreatedAtAscSubjectAsc(
            Project project, Instant now);
}
