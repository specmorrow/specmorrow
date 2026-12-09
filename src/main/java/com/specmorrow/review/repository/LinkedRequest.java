package com.specmorrow.review.repository;

/** A change request that a proposal of {@code change} answers, and who requested it. */
public record LinkedRequest(String change, Integer number, String requester) {
}
