package com.specmorrow;

import com.specmorrow.common.service.OutboxResubmitService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ContextIntegration")
class ContextIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private OutboxResubmitService outboxResubmitService;

    @Nested
    @DisplayName("loadApplicationContext")
    class LoadApplicationContext {
        @Test
        @DisplayName("Should initialize the application services")
        void contextLoads() {
            // Assert
            assertThat(outboxResubmitService).isNotNull();
        }
    }
}
