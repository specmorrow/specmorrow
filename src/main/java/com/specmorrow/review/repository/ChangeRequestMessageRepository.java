package com.specmorrow.review.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.specmorrow.review.entity.ChangeRequestMessage;
import com.specmorrow.review.entity.ChangeRequestThread;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ChangeRequestMessageRepository extends JpaRepository<ChangeRequestMessage, Long> {
    List<ChangeRequestMessage> findAllByThreadInAndDeletedAtAfterOrderByIdAsc(Collection<ChangeRequestThread> threads, Instant now);

    Optional<ChangeRequestMessage> findByClaimId(Long claimId);
}
