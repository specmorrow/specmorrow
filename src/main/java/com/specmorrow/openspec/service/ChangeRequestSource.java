package com.specmorrow.openspec.service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.specmorrow.project.entity.Project;

/**
 * What the knowledge tools need from change-request threads. The review module implements it, because it owns the
 * threads and already depends on this module (ADR sp-014); neither method checks project access, the caller does
 * (SP-K-0020, SP-K-0022).
 */
public interface ChangeRequestSource {
    /** One change request as the assistant reads it; discussions are never returned. */
    record View(String number, String path, String requirement, String status, boolean outdated, String quote, String suggestion,
            String reason, String requestedText, String currentText, String requester, List<Message> replies, List<Long> proposals) { }

    record Message(String kind, String author, String body, String status, Instant at) { }

    /** The change request with this number in the project, or empty when there is none, it is a discussion or it was deleted. */
    Optional<View> find(Project project, String subject, int number);

    /** The thread id of an {@code OPEN} change request of the project, for linking a proposal; empty otherwise. */
    Optional<Long> openThread(Project project, int number);

    /** Appends a reply by {@code subject} to the change request with this number; the caller has checked membership and that it is open. */
    void addReply(Project project, String subject, int number, String body);
}
