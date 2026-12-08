package com.specmorrow.common.reference;

import java.time.Instant;
import java.util.Properties;

import org.hibernate.MappingException;
import org.hibernate.engine.spi.SharedSessionContractImplementor;
import org.hibernate.generator.GeneratorCreationContext;
import org.hibernate.id.OptimizableGenerator;
import org.hibernate.id.enhanced.SequenceStyleGenerator;

/**
 * The {@code specmorrow_seq} id generator (pooled, 50 at a time) that also mints the entity's
 * {@code internalRef} from the id and the current time. Hibernate draws the id before auditing sets
 * {@code createdAt}, so the date in a reference is the moment of the draw, which can differ from
 * {@code createdAt} by a few milliseconds, across midnight at the worst. An entity that does not
 * implement {@link HasInternalRef} just gets its id.
 */
public class InternalRefIdGenerator extends SequenceStyleGenerator {
    private static final String SEQUENCE = "specmorrow_seq";
    private static final String INCREMENT = "50";

    @Override
    public void configure(final GeneratorCreationContext context, final Properties parameters)
            throws MappingException {
        parameters.setProperty(SEQUENCE_PARAM, SEQUENCE);
        parameters.setProperty(OptimizableGenerator.INCREMENT_PARAM, INCREMENT);
        super.configure(context, parameters);
    }

    @Override
    public Object generate(final SharedSessionContractImplementor session, final Object owner) {
        final Object id = super.generate(session, owner);
        if (owner instanceof HasInternalRef entity) {
            entity.internalRef(
                    InternalReferenceGenerator.generate(
                            entity.referenceType(), Instant.now(), ((Number) id).longValue()));
        }
        return id;
    }
}
