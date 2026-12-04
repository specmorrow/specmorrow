package com.specmorrow.common.service;

import com.specmorrow.common.entity.Revision;
import org.hibernate.envers.RevisionListener;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Stamps each Envers revision with the acting principal. The absent-principal fallback is the same
 * identity {@code PersistenceConfiguration.auditorProvider} uses for {@code created_by}/ {@code
 * modified_by} — two different names for one case (it used to say "unknown" here) made the audit
 * trail and the entity's own audit columns disagree about who acted, and only one of the two was
 * documented.
 */
public class AuditRevisionListener implements RevisionListener {
    /**
     * Async/scheduled work runs with no authentication; the same literal as the auditor provider's.
     */
    public static final String SYSTEM_PRINCIPAL = "specmorrow";

    @Override
    public void newRevision(final Object entity) {
        final Revision revision = (Revision) entity;
        // the set will implicitly persist the entity after the return
        revision.setBy(getUsername());
    }

    private String getUsername() {
        return SecurityContextHolder.getContext().getAuthentication() != null
                ? SecurityContextHolder.getContext().getAuthentication().getName()
                : SYSTEM_PRINCIPAL;
    }
}
