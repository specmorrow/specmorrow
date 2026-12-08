package com.specmorrow.review.entity;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.specmorrow.common.entity.AbstractModifyEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.envers.AuditTable;
import org.hibernate.envers.Audited;

import static lombok.AccessLevel.PROTECTED;

/** One @username span in a saved thread message, bound to the recipient's subject; see openspec/specs/comment/spec.md. */
@Entity
@Audited
@AuditTable("review_mention_audit")
@Table(name = "review_mention")
@Getter
@NoArgsConstructor(access = PROTECTED)
public class ReviewMention extends AbstractModifyEntity {
    /** A @username span in the message text. */
    public static final String MENTION = "MENTION";
    /** A change requested on the recipient's behalf; its span is -1, outside any text, so it never clashes with a mention (SP-C-0016). */
    public static final String REQUESTER = "REQUESTER";

    @Column(nullable = false, length = 16, updatable = false)
    private String kind;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "message_id", nullable = false, updatable = false)
    private ChangeRequestMessage message;

    @Column(nullable = false, updatable = false)
    private String recipient;

    // Captured at write time, so the saved text still renders after a rename.
    @Column(nullable = false, updatable = false)
    private String username;

    @Column(name = "display_name", nullable = false, updatable = false)
    private String displayName;

    @Column(name = "span_start", nullable = false, updatable = false)
    private int spanStart;

    @Column(name = "span_end", nullable = false, updatable = false)
    private int spanEnd;

    public ReviewMention(final ChangeRequestMessage message, final String recipient, final String username, final String displayName,
            final int spanStart, final int spanEnd) {
        this(MENTION, message, recipient, username, displayName, spanStart, spanEnd);
    }

    private ReviewMention(final String kind, final ChangeRequestMessage message, final String recipient, final String username,
            final String displayName, final int spanStart, final int spanEnd) {
        setCreatedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        this.kind = kind;
        this.message = message;
        this.recipient = recipient;
        this.username = username;
        this.displayName = displayName;
        this.spanStart = spanStart;
        this.spanEnd = spanEnd;
    }

    /** Lists {@code message}, a change request's opening, in the requester's My reviews. */
    public static ReviewMention forRequester(final ChangeRequestMessage message, final String recipient, final String username, final String displayName) {
        return new ReviewMention(REQUESTER, message, recipient, username, displayName, -1, -1);
    }
}
