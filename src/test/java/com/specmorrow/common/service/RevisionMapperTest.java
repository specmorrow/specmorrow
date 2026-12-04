package com.specmorrow.common.service;

import java.time.Instant;
import java.util.Date;

import com.specmorrow.dto.RevisionType;
import org.hibernate.envers.RevisionNumber;
import org.hibernate.envers.RevisionTimestamp;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.data.history.AnnotationRevisionMetadata;
import org.springframework.data.history.Revision;
import org.springframework.data.history.RevisionMetadata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("RevisionMapper")
class RevisionMapperTest {
    private static final Instant TIMESTAMP = Instant.parse("2026-02-01T10:15:30Z");

    private Revision<Long, String> revision(final RevisionMetadata.RevisionType type) {
        final com.specmorrow.common.entity.Revision entity =
                new com.specmorrow.common.entity.Revision();
        entity.setId(7L);
        entity.setRevisionTimestamp(Date.from(TIMESTAMP));
        entity.setBy("alice");
        return Revision.of(
                new AnnotationRevisionMetadata<Long>(
                        entity, RevisionNumber.class, RevisionTimestamp.class, type),
                "audited");
    }

    @Nested
    @DisplayName("metadata")
    class Metadata {
        @Test
        @DisplayName("Should map number, timestamp, and author from the revision entity")
        void mapsMetadata() {
            // Arrange
            final Revision<Long, String> source = revision(RevisionMetadata.RevisionType.UPDATE);

            // Act / Assert
            assertThat(RevisionMapper.revisionNumber(source)).isEqualTo(7);
            assertThat(RevisionMapper.revisionTimestamp(source)).isEqualTo(TIMESTAMP);
            assertThat(RevisionMapper.revisionBy(source)).isEqualTo("alice");
        }

        @ParameterizedTest
        @CsvSource({"INSERT,ADD", "UPDATE,MODIFY", "DELETE,DELETE"})
        @DisplayName("Should map each Envers revision type")
        void mapsType(final RevisionMetadata.RevisionType sourceType, final RevisionType expected) {
            // Arrange
            final Revision<Long, String> source = revision(sourceType);

            // Act / Assert
            assertThat(RevisionMapper.revisionType(source)).isEqualTo(expected);
        }

        @Test
        @DisplayName("Should reject an unknown revision type")
        void rejectsUnknownType() {
            // Arrange
            final Revision<Long, String> source = revision(RevisionMetadata.RevisionType.UNKNOWN);

            // Act / Assert
            assertThatThrownBy(() -> RevisionMapper.revisionType(source))
                    .isInstanceOf(IllegalStateException.class);
        }
    }
}
