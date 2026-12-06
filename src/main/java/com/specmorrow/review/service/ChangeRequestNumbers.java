package com.specmorrow.review.service;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Hands out the next change-request number of a project (SP-C-0018, design D2). */
@Component
@RequiredArgsConstructor
class ChangeRequestNumbers {
    private final EntityManager entities;

    /**
     * One statement, so two requests never get the same number and a number is never given out twice: the counter row is
     * locked until the transaction that opens the thread ends. see openspec/specs/comment/spec.md
     */
    @Transactional(propagation = Propagation.MANDATORY)
    int next(final long projectId) {
        return ((Number) entities.createNativeQuery("""
                INSERT INTO project_change_request_counter (project_id, last_number) VALUES (:project, 1)
                ON CONFLICT (project_id) DO UPDATE SET last_number = project_change_request_counter.last_number + 1
                RETURNING last_number""").setParameter("project", projectId).getSingleResult()).intValue();
    }
}
