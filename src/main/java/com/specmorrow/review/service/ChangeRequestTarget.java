package com.specmorrow.review.service;

/** A change-request thread operation as addressed by the API. */
public record ChangeRequestTarget(String ref, String sha, String subject, String thread, String idempotencyKey,
        Long pullRequest, Long sourceRepository) { }
