package com.specmorrow.review.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import com.specmorrow.review.entity.ChangeRequestMessage;
import com.specmorrow.review.entity.ReviewMention;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ReviewMentionRepository extends JpaRepository<ReviewMention, Long> {
    List<ReviewMention> findAllByMessageInAndKindAndDeletedAtAfterOrderBySpanStartAsc(Collection<ChangeRequestMessage> messages, String kind, Instant now);

    List<ReviewMention> findAllByMessageInAndDeletedAtAfter(Collection<ChangeRequestMessage> messages, Instant now);

    List<ReviewMention> findAllByMessageInAndRecipientAndKindAndDeletedAtAfter(Collection<ChangeRequestMessage> messages, String recipient, String kind,
            Instant now);

    /**
     * Live messages mentioning {@code recipient} in live threads of live projects the recipient may read
     * (owner, active member, or any administrator), newest first; source readability is checked by the caller.
     */
    @Query("""
            select distinct message from ReviewMention mention join mention.message message join message.thread thread join thread.project project
            where mention.recipient = :recipient and mention.deletedAt > :now and message.deletedAt > :now
              and thread.deletedAt > :now and project.deletedAt > :now
              and (:administrator = true or project.ownerSubject = :recipient
                or exists (select 1 from ProjectMember member where member.project = project
                    and member.subject = :recipient and member.deletedAt > :now))
            order by message.createdAt desc, message.internalRef desc""")
    List<ChangeRequestMessage> findReadableMessages(@Param("recipient") String recipient, @Param("administrator") boolean administrator,
            @Param("now") Instant now);

    /**
     * Opening messages of live change requests that {@code requester} raised themselves, in live projects they may read,
     * newest first; source readability is checked by the caller (SP-RV-0054).
     */
    @Query("""
            select message from ChangeRequestMessage message join message.thread thread join thread.project project
            where thread.kind = 'CHANGE_REQUEST' and message.kind = 'REQUEST' and thread.requestedBy = :requester and thread.enteredBy is null
              and message.deletedAt > :now and thread.deletedAt > :now and project.deletedAt > :now
              and (:administrator = true or project.ownerSubject = :requester
                or exists (select 1 from ProjectMember member where member.project = project
                    and member.subject = :requester and member.deletedAt > :now))
            order by message.createdAt desc, message.internalRef desc""")
    List<ChangeRequestMessage> findReadableOwnRequests(@Param("requester") String requester, @Param("administrator") boolean administrator,
            @Param("now") Instant now);

    /**
     * Opening messages of live change requests on changes whose current requester is {@code requester}, in live projects they
     * may read, newest first; source readability is checked by the caller (SP-RV-0056). The folder prefix is matched with
     * {@code locate} because change names may contain {@code _}, a {@code like} wildcard.
     */
    @Query("""
            select message from ChangeRequestMessage message join message.thread thread join thread.project project, ChangeRequester change
            where change.project = project and change.requester = :requester and change.deletedAt > :now
              and locate(concat('changes/', change.changeName, '/'), thread.path) = 1
              and thread.kind = 'CHANGE_REQUEST' and message.kind = 'REQUEST'
              and message.deletedAt > :now and thread.deletedAt > :now and project.deletedAt > :now
              and (:administrator = true or project.ownerSubject = :requester
                or exists (select 1 from ProjectMember member where member.project = project
                    and member.subject = :requester and member.deletedAt > :now))
            order by message.createdAt desc, message.internalRef desc""")
    List<ChangeRequestMessage> findReadableRequestsOnChanges(@Param("requester") String requester, @Param("administrator") boolean administrator,
            @Param("now") Instant now);
}
