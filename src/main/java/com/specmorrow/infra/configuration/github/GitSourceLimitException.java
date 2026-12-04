package com.specmorrow.infra.configuration.github;

/** A Git acquisition or read exceeded a configured bound; the reason is safe to show to project members. */
public class GitSourceLimitException extends RuntimeException {
    public GitSourceLimitException(final String reason) {
        super(reason);
    }
}
