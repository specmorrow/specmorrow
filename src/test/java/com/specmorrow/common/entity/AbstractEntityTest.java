package com.specmorrow.common.entity;

import java.time.Instant;
import java.util.HashSet;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Shared entity behavior")
class AbstractEntityTest {
    private static final class FirstEntity extends AbstractModifyEntity { }

    private static final class OtherEntity extends AbstractCreateEntity { }

    @Nested
    @DisplayName("identity")
    class Identity {
        @Test
        @DisplayName("Should compare persisted entities by type and id")
        void comparesTypeAndId() {
            // Arrange
            final FirstEntity first = new FirstEntity();
            final FirstEntity sameRow = new FirstEntity();
            final OtherEntity differentType = new OtherEntity();
            ReflectionTestUtils.setField(first, "id", 5L);
            ReflectionTestUtils.setField(sameRow, "id", 5L);
            ReflectionTestUtils.setField(differentType, "id", 5L);

            // Act / Assert
            assertThat(first).isEqualTo(sameRow).hasSameHashCodeAs(sameRow);
            assertThat(first).isNotEqualTo(differentType);
        }

        @Test
        @DisplayName(
                "Should keep unsaved instances distinct and hash stable when an id is assigned")
        void unsavedIdentity() {
            // Arrange
            final FirstEntity first = new FirstEntity();
            final FirstEntity second = new FirstEntity();
            final HashSet<FirstEntity> entities = new HashSet<>();
            entities.add(first);
            final int hashBeforePersist = first.hashCode();

            // Act
            ReflectionTestUtils.setField(first, "id", 5L);

            // Assert
            assertThat(first).isNotEqualTo(second);
            assertThat(first.hashCode()).isEqualTo(hashBeforePersist);
            assertThat(entities).contains(first);
        }
    }

    @Nested
    @DisplayName("soft deletion")
    class SoftDeletion {
        @Test
        @DisplayName("Should initialize the active sentinel and record a deletion reason")
        void deletesWithReason() {
            // Arrange
            final FirstEntity entity = new FirstEntity();
            final Instant deletedAt = Instant.parse("2026-10-13T12:00:00Z");

            // Act / Assert
            entity.onCreate();
            assertThat(entity.isDeleted()).isFalse();
            entity.delete(deletedAt, DeletedReason.ARCHIVED);
            assertThat(entity.isDeleted()).isTrue();
            assertThat(entity.getDeletedAt()).isEqualTo(deletedAt);
            assertThat(entity.getDeletedReason()).isEqualTo(DeletedReason.ARCHIVED);
        }

        @Test
        @DisplayName("Should copy the auditing principal when a deletion is flushed")
        void recordsDeleter() {
            // Arrange
            final FirstEntity entity = new FirstEntity();
            ReflectionTestUtils.setField(entity, "modifiedBy", "alice");
            entity.onCreate();
            entity.delete(Instant.parse("2026-10-13T12:00:00Z"));

            // Act
            entity.onDelete();

            // Assert
            assertThat(entity.getDeletedBy()).isEqualTo("alice");
            assertThat(entity.getDeletedReason()).isEqualTo(DeletedReason.OTHER);
        }
    }
}
