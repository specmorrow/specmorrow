package com.specmorrow.common.service;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.modulith.events.IncompleteEventPublications;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Resubmits incomplete Spring Modulith event publications while the application stays up.
 *
 * <p>{@link IncompleteEventPublications} spans the whole application context, so a single job
 * resubmits outbox entries for every module, not just one.
 *
 * <p>Two bounds on how hard it retries. Each run resubmits at most {@link #MAX_PER_RUN}
 * publications, and after a failed run it skips runs with exponential backoff. Without either, a
 * repeatedly failing listener would otherwise be retried every 60 seconds, producing failed
 * attempts and stack traces indefinitely.
 *
 * <p>The backoff counters are per instance, not shared: ShedLock decides which instance runs, and
 * an instance that has not yet seen a failure starts at full rate. That is deliberate — the point
 * is to stop one instance repeatedly invoking a failing listener, not to coordinate a global retry
 * schedule.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class OutboxResubmitService {
    private static final Duration MIN_AGE = Duration.ofMinutes(1);

    /** Publications resubmitted per run, so one run cannot fan out over an unbounded backlog. */
    private static final int MAX_PER_RUN = 100;

    /** Caps the backoff at 2^6 = 64 skipped runs, i.e. roughly an hour between attempts. */
    private static final int MAX_BACKOFF_EXPONENT = 6;

    private final IncompleteEventPublications incompleteEventPublications;

    private int consecutiveFailures;
    private int runsToSkip;

    @Scheduled(fixedDelayString = "PT1M")
    @SchedulerLock(name = "outbox-resubmit")
    public void resubmitIncompletePublications() {
        if (runsToSkip > 0) {
            runsToSkip--;
            return;
        }

        final Instant threshold = Instant.now().minus(MIN_AGE);
        final AtomicInteger budget = new AtomicInteger(MAX_PER_RUN);
        try {
            // The predicate is the API's own filter; the budget rides along on it so a run stops
            // after MAX_PER_RUN rather than resubmitting the whole backlog at once.
            incompleteEventPublications.resubmitIncompletePublications(
                    publication ->
                            publication.getPublicationDate().isBefore(threshold)
                                    && budget.decrementAndGet() >= 0);
            consecutiveFailures = 0;
        } catch (final RuntimeException e) {
            consecutiveFailures = Math.min(consecutiveFailures + 1, MAX_BACKOFF_EXPONENT);
            runsToSkip = (1 << consecutiveFailures) - 1;
            log.warn(
                    "Outbox resubmission failed {} time(s) in a row; skipping the next {} run(s)",
                    consecutiveFailures,
                    runsToSkip,
                    e);
        }
    }
}
