package com.specmorrow.openspec.mapper;

import java.time.Instant;

import com.specmorrow.dto.ChangePullRequestCollectionDto;
import com.specmorrow.openspec.entity.PullRequestSyncState;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("PullRequestMapper")
class PullRequestMapperTest {
    @Nested
    @DisplayName("collection")
    class Collection {
        @Test
        @DisplayName("Should retain synchronization status when no collection has been imported")
        void retainsStatusWithoutPayload() {
            // Arrange
            final Instant attempted = Instant.parse("2026-10-16T14:00:00Z");
            final Instant successful = attempted.minusSeconds(900);
            final Instant retry = attempted.plusSeconds(60);
            final PullRequestSyncState state = new PullRequestSyncState(1L, attempted, successful, null, "Rate limited");
            state.setRetryAfter(retry);
            final PullRequestMapper mapper = Mappers.getMapper(PullRequestMapper.class);
            // Act
            final ChangePullRequestCollectionDto result = mapper.collection(state, JsonMapper.builder().build());
            // Assert
            assertThat(result.getAvailable()).isFalse();
            assertThat(result.getPullRequests()).isEmpty();
            assertThat(result.getLastAttemptAt()).isEqualTo(attempted);
            assertThat(result.getLastSuccessfulAt()).isEqualTo(successful);
            assertThat(result.getError()).isEqualTo("Rate limited");
            assertThat(result.getRetryAfter()).isEqualTo(retry);
        }
    }
}
