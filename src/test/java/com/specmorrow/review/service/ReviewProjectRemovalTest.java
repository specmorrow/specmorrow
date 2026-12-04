package com.specmorrow.review.service;

import java.time.Instant;
import java.util.List;

import com.specmorrow.common.entity.DeletedReason;
import com.specmorrow.project.entity.Project;
import com.specmorrow.review.entity.ChangeRequestMessage;
import com.specmorrow.review.entity.ChangeRequestThread;
import com.specmorrow.review.entity.ChangeRequester;
import com.specmorrow.review.entity.RequirementDecision;
import com.specmorrow.review.entity.ReviewMention;
import com.specmorrow.review.repository.ChangeRequestMessageRepository;
import com.specmorrow.review.repository.ChangeRequestThreadRepository;
import com.specmorrow.review.repository.ChangeRequesterRepository;
import com.specmorrow.review.repository.RequirementDecisionRepository;
import com.specmorrow.review.repository.ReviewMentionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("ReviewProjectRemoval")
class ReviewProjectRemovalTest {
    @Mock
    private RequirementDecisionRepository decisions;
    @Mock
    private ChangeRequestThreadRepository threads;
    @Mock
    private ChangeRequestMessageRepository messages;
    @Mock
    private ReviewMentionRepository mentions;
    @Mock
    private ChangeRequesterRepository requesters;
    @InjectMocks
    private ReviewProjectRemoval removal;

    @Nested
    @DisplayName("projectRemoved")
    class ProjectRemoved {
        @Test
        @DisplayName("Should archive the project's decisions, threads, messages, mentions and requesters at the removal time")
        void archivesReviewData() {
            // Arrange
            final Instant at = Instant.parse("2026-11-18T10:00:00Z");
            final Project project = new Project("Project", "owner");
            final RequirementDecision decision = new RequirementDecision(project, 1, "specs/a/spec.md", "R", "hash", "APPROVED", "owner");
            final ChangeRequestThread thread = new ChangeRequestThread(project, 1, null, "specs/a/spec.md", "R", "hash", "text", "owner");
            final ChangeRequestMessage message = new ChangeRequestMessage(thread, "OPENED", "Ask @ada", "OPEN", "owner", null);
            final ReviewMention mention = new ReviewMention(message, "ada", "ada", "Ada", 4, 8);
            final ChangeRequester requester = new ChangeRequester(project, "demo", "ada", "owner", null);
            when(decisions.findAllByProjectAndDeletedAtAfter(eq(project), eq(at))).thenReturn(List.of(decision));
            when(threads.findAllByProjectAndDeletedAtAfter(eq(project), eq(at))).thenReturn(List.of(thread));
            when(messages.findAllByThreadInAndDeletedAtAfterOrderByIdAsc(eq(List.of(thread)), eq(at))).thenReturn(List.of(message));
            when(mentions.findAllByMessageInAndDeletedAtAfter(eq(List.of(message)), eq(at))).thenReturn(List.of(mention));
            when(requesters.findAllByProjectAndDeletedAtAfter(eq(project), eq(at))).thenReturn(List.of(requester));

            // Act
            removal.projectRemoved(project, at);

            // Assert
            assertThat(List.of(decision, thread, message, mention, requester)).allSatisfy(row -> {
                assertThat(row.getDeletedAt()).isEqualTo(at);
                assertThat(row.getDeletedReason()).isEqualTo(DeletedReason.ARCHIVED);
            });
        }
    }
}
