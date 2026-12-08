package com.specmorrow.common.service;

import java.time.Instant;

import com.specmorrow.dto.RevisionType;
import org.springframework.data.history.Revision;

/**
 * The revision-metadata half of every history response: the four fields that are identical whatever
 * entity is being audited. Each domain mapper builds its own entity snapshot and pairs it with
 * these — before this existed, {@code toRevisionType} was copy-pasted into all six of them and the
 * author was not exposed at all.
 *
 * <p>Not a MapStruct mapper: reading the author means unwrapping the revision metadata's {@code
 * getDelegate()} to the service's own {@link com.specmorrow.common.entity.Revision} entity, which
 * is a cast, not a field mapping.
 */
public final class RevisionMapper {
    private RevisionMapper() { }

    public static Integer revisionNumber(final Revision<Long, ?> revision) {
        return revision.getRequiredRevisionNumber().intValue();
    }

    public static Instant revisionTimestamp(final Revision<Long, ?> revision) {
        return revision.getRequiredRevisionInstant();
    }

    public static RevisionType revisionType(final Revision<Long, ?> revision) {
        return switch (revision.getMetadata().getRevisionType()) {
            case INSERT -> RevisionType.ADD;
            case UPDATE -> RevisionType.MODIFY;
            case DELETE -> RevisionType.DELETE;
            case UNKNOWN -> throw new IllegalStateException("Unknown Envers revision type");
        };
    }

    /**
     * The principal {@code AuditRevisionListener} stamped on this revision — an authenticated
     * username, or {@code specmorrow} for a change made outside a request.
     */
    public static String revisionBy(final Revision<Long, ?> revision) {
        // The delegate is null for a revision that no listener stamped; Spring Data's signature hides that.
        return java.util.Optional.ofNullable((com.specmorrow.common.entity.Revision) revision.getMetadata().getDelegate())
                .map(com.specmorrow.common.entity.Revision::getBy)
                .orElse(null);
    }
}
