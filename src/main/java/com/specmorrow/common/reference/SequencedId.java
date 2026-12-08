package com.specmorrow.common.reference;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.hibernate.annotations.IdGeneratorType;

/**
 * Marks an id to be drawn from the {@code specmorrow_seq} sequence by {@link InternalRefIdGenerator},
 * which also mints the {@code internalRef} of an entity that implements {@link HasInternalRef}. The
 * reference is therefore set at {@code persist()}, so a plain {@code save} returns an entity that
 * already has it. The id strategy must stay a sequence, not {@code IDENTITY}, because the
 * reference embeds the id.
 */
@IdGeneratorType(InternalRefIdGenerator.class)
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.METHOD})
public @interface SequencedId {
}
