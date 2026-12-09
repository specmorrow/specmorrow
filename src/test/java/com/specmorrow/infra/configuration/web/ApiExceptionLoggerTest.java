package com.specmorrow.infra.configuration.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
@DisplayName("ApiExceptionLogger")
class ApiExceptionLoggerTest {
    private final ApiExceptionLogger logger = new ApiExceptionLogger();

    @Nested
    @DisplayName("resolveException")
    class ResolveException {
        @Test
        @DisplayName("Should warn with the problem detail and leave the response to the advices when a client error is thrown")
        void logsClientError(final CapturedOutput output) {
            // Arrange
            final MockHttpServletRequest request = new MockHttpServletRequest("PUT", "/api/things/1");
            request.setQueryString("secret=value");
            final ResponseStatusException error = new ResponseStatusException(HttpStatus.CONFLICT, "stale version", new RuntimeException("submitted-value"));
            // Act
            final Object result = logger.resolveException(request, new MockHttpServletResponse(), null, error);
            // Assert
            assertThat(result).isNull();
            assertThat(output).contains("WARN").contains("PUT /api/things/1 -> 409: ")
                    .doesNotContain("secret=value").doesNotContain("submitted-value");
        }

        @Test
        @DisplayName("Should log the stack trace at error when an unexpected exception is thrown")
        void logsUnexpected(final CapturedOutput output) {
            // Arrange
            final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/things");
            // Act
            final Object result = logger.resolveException(request, new MockHttpServletResponse(), null, new IllegalStateException("boom"));
            // Assert
            assertThat(result).isNull();
            assertThat(output).contains("ERROR").contains("POST /api/things failed").contains("IllegalStateException: boom");
        }
    }
}
