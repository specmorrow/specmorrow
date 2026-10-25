package com.specmorrow.review.repository;

import com.specmorrow.review.entity.DecisionOperationOutcome;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface DecisionOperationOutcomeRepository extends JpaRepository<DecisionOperationOutcome, Long> { }
