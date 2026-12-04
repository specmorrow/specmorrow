package com.specmorrow.project;

import java.util.UUID;

import com.specmorrow.BaseIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("DeleteProjectIdempotency")
class DeleteProjectIdempotencyTest extends BaseIntegrationTest {
    @Nested
    @DisplayName("deleteProject")
    class Delete {
        @Test
        @DisplayName("Should replay a successful removal with the same key")
        void replaysRemoval() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            final String key = UUID.randomUUID().toString();

            // Act
            final ResultActions first = projects().deleteProject(ref, owner, true, key);
            final ResultActions replay = projects().deleteProject(ref, owner, true, key);

            // Assert
            first.andExpect(status().isNoContent());
            replay.andExpect(status().isNoContent());
            projects().getProject(ref, owner, true).andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Should return not found and keep the project when the key belongs to another project's removal")
        void rejectsKeyFromAnotherProject() throws Exception {
            // Arrange
            final String owner = subject();
            final String removed = projects().createOwnedProject(owner);
            final String kept = projects().createOwnedProject(owner);
            final String key = UUID.randomUUID().toString();
            projects().deleteProject(removed, owner, true, key).andExpect(status().isNoContent());

            // Act
            final ResultActions reused = projects().deleteProject(kept, owner, true, key);

            // Assert
            reused.andExpect(status().isNotFound());
            projects().getProject(kept, owner, true).andExpect(status().isOk());
        }
    }
}
