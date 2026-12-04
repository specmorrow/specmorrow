package com.specmorrow.openspec;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.openspec.entity.GitHubRepositoryBinding;
import com.specmorrow.openspec.exception.InvalidOpenSpecImportException;
import com.specmorrow.openspec.repository.GitHubRepositoryBindingRepository;
import com.specmorrow.openspec.service.PullRequestImportService;
import com.specmorrow.openspec.service.PullRequestMutationService;
import com.specmorrow.openspec.service.PullRequestPersistenceService;
import com.specmorrow.openspec.service.PullRequestSweepService;
import com.specmorrow.project.service.ProjectAccessService;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@DisplayName("Pull request distributed scheduling")
class PullRequestSchedulingTest extends BaseIntegrationTest {
    @MockitoBean PullRequestImportService importer;
    @Autowired LockProvider locks;
    @Autowired org.springframework.context.ApplicationContext context;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactions;
    @Autowired PullRequestSweepService sweep;
    @Autowired PullRequestMutationService sync;
    @Autowired PullRequestPersistenceService persistence;
    @Autowired GitHubRepositoryBindingRepository bindings;
    @Autowired ProjectAccessService access;

    @Nested
    @DisplayName("discover")
    class Discover {
        @Test
        @DisplayName("Should skip the scheduler proxy when another node owns the JDBC dispatch lock")
        void competingNodeSkips() {
            // Arrange
            final SimpleLock lock = locks.lock(new LockConfiguration(Instant.now(), "github-change-pr-discovery", Duration.ofMinutes(14), Duration.ZERO)).orElseThrow();
            try {
                // Act
                sweep.discover();
                // Assert
                verifyNoInteractions(importer);
            } finally {
                lock.unlock();
            }
        }

        @Test
        @DisplayName("Should prevent a cancelled late import from publishing over a subsequent successful generation")
        void deadlinePreventsLatePublication() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            final GitHubRepositoryBinding binding = bindings.save(new GitHubRepositoryBinding(access.requireAccess(ref, owner), "app", 1, 1234, "acme", "specs", "main"));
            final CountDownLatch release = new CountDownLatch(1);
            final CountDownLatch finished = new CountDownLatch(1);
            when(importer.fetch(any(), any(), any())).thenAnswer(call -> {
                try {
                    release.await(1, TimeUnit.SECONDS);
                } catch (final InterruptedException cancelled) {
                    release.await(1, TimeUnit.SECONDS);
                } finally {
                    finished.countDown();
                }
                return List.of();
            });
            // Act / Assert
            assertThatThrownBy(() -> sync.synchronize(binding, owner, null, Duration.ofMillis(30))).isInstanceOf(InvalidOpenSpecImportException.class);
            assertThat(persistence.read(binding.getId()).getAvailable()).isFalse();
            release.countDown();
            assertThat(finished.await(2, TimeUnit.SECONDS)).isTrue();
            when(importer.fetch(any(), any(), any())).thenReturn(List.of());
            assertThat(sync.synchronize(binding, owner, null).getAvailable()).isTrue();
            assertThat(persistence.read(binding.getId()).getAvailable()).isTrue();
        }

        @Test
        @DisplayName("Should disable timer registration without removing the JDBC lock provider")
        void schedulingDisabled() {
            // Act / Assert
            assertThat(context.getEnvironment().getProperty("scheduling.enabled", Boolean.class)).isFalse();
            assertThat(context.getBeansOfType(com.specmorrow.infra.configuration.scheduler.EnableSchedulingConfiguration.class)).isEmpty();
            assertThat(context.getBean(LockProvider.class)).isSameAs(locks);
        }

        @Test
        @DisplayName("Should permit recovery after a crashed holder's JDBC lease expires")
        void expiredLeaseRecovery() {
            // Arrange
            final String name = "pr-recovery-" + java.util.UUID.randomUUID();
            locks.lock(new LockConfiguration(Instant.now(), name, Duration.ofMinutes(10), Duration.ZERO)).orElseThrow();
            // Act
            final Integer updated = new org.springframework.transaction.support.TransactionTemplate(transactions).execute(status -> jdbc.update("update shedlock set lock_until = timezone('utc', current_timestamp) - interval '1 second' where name = ?", name));
            final LockProvider secondNode = new net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider(
                    net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider.Configuration.builder().withJdbcTemplate(jdbc).usingDbTime().build());
            final java.util.Optional<SimpleLock> recovered = secondNode.lock(new LockConfiguration(Instant.now(), name, Duration.ofMinutes(10), Duration.ZERO));
            // Assert
            assertThat(updated).isEqualTo(1);
            assertThat(recovered).isPresent();
            recovered.orElseThrow().unlock();
        }

        @Test
        @DisplayName("Should refuse publication when a binding is disconnected during remote retrieval")
        void bindingInvalidation() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            final GitHubRepositoryBinding binding = bindings.save(new GitHubRepositoryBinding(access.requireAccess(ref, owner), "app", 1, 1234, "acme", "specs", "main"));
            persistence.publish(binding, List.of(), Instant.now(), () -> { }, owner, null);
            when(importer.fetch(any(), any(), any())).thenAnswer(call -> {
                new org.springframework.transaction.support.TransactionTemplate(transactions).executeWithoutResult(status -> {
                    final GitHubRepositoryBinding current = bindings.findById(binding.getId()).orElseThrow();
                    current.delete(Instant.now());
                    bindings.saveAndFlush(current);
                });
                return List.of();
            });
            // Act
            final org.springframework.test.web.servlet.ResultActions response = openSpecs().syncOpenSpecChangePullRequests(ref, owner, null);
            // Assert
            response.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isNotFound());
            assertThat(persistence.read(binding.getId()).getAvailable()).isTrue();
        }
    }
}
