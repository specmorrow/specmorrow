package com.specmorrow.common.reference;

/** Implemented by an entity whose {@code internalRef} the id generator mints at {@code persist()}. */
public interface HasInternalRef {
    ReferenceType referenceType();

    /** Called once by the id generator, with the reference minted from the entity's id. */
    void internalRef(String internalRef);
}
