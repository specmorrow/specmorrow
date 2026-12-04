package com.specmorrow.project.repository;

import com.specmorrow.project.entity.ProjectOperationOutcome;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ProjectOperationOutcomeRepository
        extends JpaRepository<ProjectOperationOutcome, Long> { }
