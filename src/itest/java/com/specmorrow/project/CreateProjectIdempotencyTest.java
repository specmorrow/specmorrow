package com.specmorrow.project;

import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.dto.CreateProjectRequest;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.web.servlet.ResultActions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("CreateProjectIdempotency")
@RequiredArgsConstructor
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class CreateProjectIdempotencyTest extends BaseIntegrationTest {
    private final JdbcTemplate jdbcTemplate;

    @Nested
    @DisplayName("createProject")
    class Create {
        @Test
        @DisplayName("Should replay project creation and reject a changed request")
        void replaysProjectCreationAndRejectsChangedRequest() throws Exception {
            // Arrange
            final String administrator = subject();
            final String key = UUID.randomUUID().toString();
            final CreateProjectRequest request =
                    ProjectITestFixture.projectRequest("Idempotent project");
            final CreateProjectRequest changedRequest =
                    ProjectITestFixture.projectRequest("Changed project");

            // Act
            final ResultActions first = projects().createProject(request, administrator, true, key);
            final ResultActions replay =
                    projects().createProject(request, administrator, true, key);
            final ResultActions changed =
                    projects().createProject(changedRequest, administrator, true, key);

            // Assert
            first.andExpect(status().isCreated());
            final String internalRef =
                    JsonPath.read(
                            first.andReturn().getResponse().getContentAsString(), "$.internalRef");
            replay.andExpect(status().isCreated())
                    .andExpect(jsonPath("$.internalRef").value(internalRef));
            changed.andExpect(status().isConflict());
            assertEquals(
                    1,
                    jdbcTemplate.queryForObject(
                            "select count(*) from project where owner_subject = ? and name = ?",
                            Integer.class,
                            administrator,
                            "Idempotent project"));
        }
    }
}
