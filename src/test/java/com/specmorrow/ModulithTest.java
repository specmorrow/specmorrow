package com.specmorrow;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

@DisplayName("Modulith")
class ModulithTest {

    @Nested
    @DisplayName("verifyModules")
    class VerifyModules {
        @Test
        @DisplayName("Should report no module boundary violations")
        void modulesHaveNoViolations() {
            // Act / Assert
            ApplicationModules.of(SpecmorrowApplication.class).verify();
        }
    }
}
