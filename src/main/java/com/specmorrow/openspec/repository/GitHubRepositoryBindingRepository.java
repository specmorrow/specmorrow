package com.specmorrow.openspec.repository;

import java.time.Instant;
import java.util.Optional;

import com.specmorrow.openspec.entity.GitHubRepositoryBinding;
import com.specmorrow.project.entity.Project;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface GitHubRepositoryBindingRepository
        extends JpaRepository<GitHubRepositoryBinding, Long> {
    java.util.List<GitHubRepositoryBinding> findAllByProjectOrderByIdDesc(Project project);

    java.util.List<GitHubRepositoryBinding> findAllByDeletedAtAfterOrderByIdAsc(Instant now);

    Optional<GitHubRepositoryBinding> findByProjectAndDeletedAtAfter(Project project, Instant now);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select b from GitHubRepositoryBinding b where b.id = :id and b.deletedAt > :now")
    Optional<GitHubRepositoryBinding> lockActiveById(Long id, Instant now);

    Optional<GitHubRepositoryBinding> findByIdAndDeletedAtAfter(Long id, Instant now);
}
