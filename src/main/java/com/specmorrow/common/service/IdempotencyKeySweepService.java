package com.specmorrow.common.service;

import java.time.Instant;

import com.specmorrow.common.configuration.IdempotencyKeyProperties;
import com.specmorrow.common.repository.IdempotencyKeyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Purges expired shared claims; retention must cover every duplicate-detection window (see {@code
 * openspec/specs/service-idempotency/spec.md}).
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class IdempotencyKeySweepService {
    private final IdempotencyKeyRepository repository;
    private final IdempotencyKeyProperties properties;

    @Scheduled(fixedDelayString = "PT1H")
    @SchedulerLock(name = "idempotency-key-sweep")
    public void sweepExpiredKeys() {
        final Instant threshold = Instant.now().minus(properties.getRetention());
        final long deleted = repository.deleteByCreatedAtBefore(threshold);
        log.info("Purged {} expired idempotency keys older than {}", deleted, threshold);
    }
}
