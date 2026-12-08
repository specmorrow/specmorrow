package com.specmorrow.review.service;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import com.specmorrow.account.AccountDirectory.Person;
import com.specmorrow.dto.MentionRequest;
import com.specmorrow.project.entity.Project;
import com.specmorrow.review.entity.ChangeRequestMessage;
import com.specmorrow.review.entity.ReviewMention;
import com.specmorrow.review.exception.ChangeRequestInvalidException;
import com.specmorrow.review.repository.ReviewMentionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Checks and saves the @username mentions of a new thread message; see openspec/specs/comment/spec.md (SP-C-0014). */
@Service
@Transactional
@RequiredArgsConstructor
public class MessageMentionWriter {
    static final String INVALID_SPAN = "A mention does not match its position in the message";
    // One message for every recipient problem, so a rejection does not tell whether an account exists.
    static final String INVALID_RECIPIENT = "A mention does not match a member of this project";
    static final String INVALID_REQUESTER = "The requester is not a member of this project";
    private final ProjectMemberCheck members;
    private final ReviewMentionRepository mentions;

    /** A checked mention, ready to save once its message is. */
    record Resolved(String subject, String username, String displayName, int start, int end) { }

    /** Checks {@code requested} against {@code text}, the stripped message, and the project's enabled members. */
    List<Resolved> resolve(final Project project, final String text, final List<MentionRequest> requested) {
        if (requested == null || requested.isEmpty()) {
            return List.of();
        }
        if (text == null || requested.stream().anyMatch(item -> item.getStart() == null || item.getEnd() == null)) {
            throw new ChangeRequestInvalidException(INVALID_SPAN);
        }
        final List<MentionRequest> ordered = requested.stream().sorted(Comparator.comparing(MentionRequest::getStart)).toList();
        int previousEnd = 0;
        for (final MentionRequest item : ordered) {
            // UTF-16 offsets: an @username starts at an @ and cannot end inside a surrogate pair or overlap the previous one.
            if (item.getStart() < previousEnd || item.getEnd() <= item.getStart() + 1 || item.getEnd() > text.length()
                    || text.charAt(item.getStart()) != '@' || item.getEnd() < text.length() && Character.isLowSurrogate(text.charAt(item.getEnd()))) {
                throw new ChangeRequestInvalidException(INVALID_SPAN);
            }
            previousEnd = item.getEnd();
        }
        final Map<String, Person> people = members.enabledMembers(project, ordered.stream().map(MentionRequest::getSubject)
                .collect(Collectors.toCollection(LinkedHashSet::new)), INVALID_RECIPIENT);
        return ordered.stream().map(item -> {
            final Person person = people.get(item.getSubject());
            if (person == null || !Objects.equals(text.substring(item.getStart() + 1, item.getEnd()), person.username())) {
                throw new ChangeRequestInvalidException(INVALID_RECIPIENT);
            }
            return new Resolved(person.subject(), person.username(), person.displayName(), item.getStart(), item.getEnd());
        }).toList();
    }

    /** The enabled, active project member named as a change request's requester (SP-C-0016). */
    Person requester(final Project project, final String subject) {
        return members.enabledMembers(project, Set.of(subject), INVALID_REQUESTER).get(subject);
    }

    /** Lists a change request's opening message in the requester's My reviews. */
    void saveRequester(final ChangeRequestMessage opening, final Person requester) {
        mentions.save(ReviewMention.forRequester(opening, requester.subject(), requester.username(), requester.displayName()));
    }

    void save(final ChangeRequestMessage message, final List<Resolved> resolved) {
        mentions.saveAll(resolved.stream().map(item -> new ReviewMention(message, item.subject(), item.username(), item.displayName(),
                item.start(), item.end())).toList());
    }
}
