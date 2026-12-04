package com.specmorrow.infra.configuration.scheduler;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Registers Spring's {@code @Scheduled} trigger machinery, gated by {@code scheduling.enabled}
 * (default {@code true}; service-scheduling spec "Scheduling can be toggled").
 *
 * <p>Split out from {@link SchedulerConfiguration} rather than adding the
 * {@code @ConditionalOnProperty} there directly: a condition on that class would also gate
 * {@code @EnableSchedulerLock} and the {@code LockProvider} bean, and disabling scheduling must
 * only stop jobs firing on a timer — it must not weaken the lock machinery a test then wants to
 * exercise directly (the itest profile sets this property {@code false} for exactly that reason).
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "scheduling.enabled", matchIfMissing = true)
public class EnableSchedulingConfiguration { }
