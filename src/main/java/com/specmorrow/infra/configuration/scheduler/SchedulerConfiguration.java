package com.specmorrow.infra.configuration.scheduler;

import javax.sql.DataSource;

import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Configuration for ShedLock distributed locking. ShedLock ensures that scheduled tasks executed in
 * a clustered environment only execute on a single node at the same time.
 *
 * <p>Deliberately does NOT carry {@code @EnableScheduling} — see {@link
 * EnableSchedulingConfiguration}. The {@code scheduling.enabled} toggle (service-scheduling spec,
 * "Scheduling can be toggled") must stop {@code @Scheduled} triggers from firing without weakening
 * this lock machinery: a test can still call a {@code @SchedulerLock}-annotated method directly on
 * its bean and observe the real lock, even while triggers are disabled.
 */
@Configuration
@EnableSchedulerLock(defaultLockAtMostFor = "10m")
public class SchedulerConfiguration {

    @Bean
    public LockProvider lockProvider(final DataSource dataSource) {
        // usingDbTime() makes ShedLock read lock timestamps from the database clock
        // instead of each application node's wall clock, so clock skew across
        // instances can't cause premature lock expiry or overlapping execution.
        return new JdbcTemplateLockProvider(
                JdbcTemplateLockProvider.Configuration.builder()
                        .withJdbcTemplate(new JdbcTemplate(dataSource))
                        .usingDbTime()
                        .build());
    }
}
