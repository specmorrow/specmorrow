package com.specmorrow.common.service;

import com.specmorrow.common.entity.Revision;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("AuditRevisionListener")
class AuditRevisionListenerTest {
    private final AuditRevisionListener listener = new AuditRevisionListener();

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Nested
    @DisplayName("newRevision")
    class NewRevision {
        @Test
        @DisplayName("Should record the authenticated principal")
        void authenticated() {
            // Arrange
            SecurityContextHolder.getContext()
                    .setAuthentication(new TestingAuthenticationToken("alice", "n/a"));
            final Revision revision = new Revision();

            // Act
            listener.newRevision(revision);

            // Assert
            assertThat(revision.getBy()).isEqualTo("alice");
        }

        @Test
        @DisplayName("Should record the system principal outside a request")
        void system() {
            // Arrange
            final Revision revision = new Revision();

            // Act
            listener.newRevision(revision);

            // Assert
            assertThat(revision.getBy()).isEqualTo(AuditRevisionListener.SYSTEM_PRINCIPAL);
        }
    }
}
