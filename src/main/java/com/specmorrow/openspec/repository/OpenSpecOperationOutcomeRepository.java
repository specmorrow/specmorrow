package com.specmorrow.openspec.repository;

import java.util.Optional;

import com.specmorrow.openspec.entity.OpenSpecOperationOutcome;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface OpenSpecOperationOutcomeRepository
        extends JpaRepository<OpenSpecOperationOutcome, Long> {
    @EntityGraph(attributePaths = {"binding", "snapshot"})
    Optional<OpenSpecOperationOutcome> findByIdAndProject_Id(Long id, Long projectId);
}
