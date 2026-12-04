package com.specmorrow.common.reference;

import java.time.Instant;
import java.util.EnumSet;

import com.specmorrow.common.entity.AbstractCreateEntity;
import org.hibernate.engine.spi.SharedSessionContractImplementor;
import org.hibernate.generator.AnnotationBasedGenerator;
import org.hibernate.generator.BeforeExecutionGenerator;
import org.hibernate.generator.EventType;
import org.hibernate.generator.GeneratorCreationContext;

/**
 * Generates {@code internalRef} just before the owning entity's {@code INSERT} is built, so id and
 * reference go out in the same statement — no post-insert write, no window where the row exists
 * without its reference. Requires the entity's id to already be assigned at this point, which means
 * the id generation strategy MUST be {@code GenerationType.SEQUENCE} (id fetched at {@code
 * persist()} time), not {@code IDENTITY} (id only known after {@code INSERT} executes — see
 * design.md Decision 1).
 */
public class InternalRefValueGenerator
        implements BeforeExecutionGenerator, AnnotationBasedGenerator<GeneratedInternalRef> {
    private ReferenceType referenceType;

    @Override
    public void initialize(
            final GeneratedInternalRef annotation, final GeneratorCreationContext context) {
        this.referenceType = annotation.referenceType();
    }

    @Override
    public Object generate(
            final SharedSessionContractImplementor session,
            final Object owner,
            final Object currentValue,
            final EventType eventType) {
        final AbstractCreateEntity entity = (AbstractCreateEntity) owner;
        final Long id = entity.getId();
        if (id == null) {
            throw new IllegalStateException(
                    "Cannot generate internalRef: entity id is null. The id generation strategy"
                            + " must be GenerationType.SEQUENCE (id assigned before INSERT), not"
                            + " IDENTITY.");
        }
        final Instant createdAt = entity.getCreatedAt();
        if (createdAt == null) {
            throw new IllegalStateException(
                    "Cannot generate internalRef: entity createdAt is null. Expected @CreatedDate"
                            + " auditing to have run (via @PrePersist) before this generator.");
        }
        return InternalReferenceGenerator.generate(referenceType, createdAt, id);
    }

    @Override
    public EnumSet<EventType> getEventTypes() {
        return EnumSet.of(EventType.INSERT);
    }
}
