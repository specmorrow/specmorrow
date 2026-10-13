package com.specmorrow.common.reference;

/**
 * Entity-kind code embedded in a generated {@code internalRef} (see {@link
 * InternalReferenceGenerator}). Codes MUST be kept in sync with any other service that mints or
 * parses references for the same entity kinds.
 */
public enum ReferenceType {
    PROJECT(10),
    REVIEW(20),
    COMMENT(40);

    private final int code;

    ReferenceType(final int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}
