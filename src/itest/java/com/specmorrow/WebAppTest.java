package com.specmorrow;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("WebAppTest")
class WebAppTest extends BaseIntegrationTest {

    @Nested
    @DisplayName("app shell")
    class AppShell {

        @Test
        @DisplayName("Should answer the root with the app shell")
        void servesRoot() throws Exception {
            // Act / Assert: Spring Boot's welcome page forwards; MockMvc does not follow forwards
            mockMvc.perform(get("/"))
                    .andExpect(status().isOk())
                    .andExpect(forwardedUrl("index.html"));
        }

        @Test
        @DisplayName("Should serve the app without a token and make the browser revalidate it")
        void servesIndexAnonymously() throws Exception {
            // Act / Assert
            mockMvc.perform(get("/index.html"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("<app-root>")))
                    .andExpect(content().string(containsString("runtime-config.js")))
                    .andExpect(header().string("Cache-Control", containsString("no-cache")));
        }

        @Test
        @DisplayName("Should answer an app route with the app shell")
        void servesAppRoutes() throws Exception {
            // Act / Assert
            mockMvc.perform(get("/projects/PRJ-0001/changes"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("<app-root>")));
        }

        @Test
        @DisplayName("Should serve a built asset without a token")
        void servesAssets() throws Exception {
            // Act / Assert
            mockMvc.perform(get("/logo.png"))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType("image/png"));
        }

        @Test
        @DisplayName("Should return 404 for a missing file instead of the app shell")
        void missingFileIsNotFound() throws Exception {
            // Act / Assert
            mockMvc.perform(get("/main-MISSING.js")).andExpect(status().isNotFound());
        }
    }

    @Nested
    @DisplayName("api boundary")
    class ApiBoundary {

        @Test
        @DisplayName("Should still reject an anonymous API request")
        void apiRequiresToken() throws Exception {
            // Act / Assert
            mockMvc.perform(get("/api/no-such-resource")).andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Should return 404 for an unknown API path instead of the app shell")
        void unknownApiPathIsNotFound() throws Exception {
            // Act / Assert
            mockMvc.perform(get("/api/no-such-resource").with(token(subject(), false)))
                    .andExpect(status().isNotFound());
        }
    }

    @Nested
    @DisplayName("runtime config")
    class RuntimeConfig {

        @Test
        @DisplayName("Should serve the configured OIDC authority and client ID as a script")
        void servesRuntimeConfig() throws Exception {
            // Act / Assert
            mockMvc.perform(get("/runtime-config.js"))
                    .andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith("text/javascript"))
                    .andExpect(header().string("Cache-Control", containsString("no-cache")))
                    .andExpect(
                            content()
                                    .string(
                                            "window.__SPECMORROW_CONFIG__ = {"
                                                    + "\"keycloakAuthority\":"
                                                    + "\"https://keycloak.example.com/realms/specmorrow\","
                                                    + "\"keycloakClientId\":\"specmorrow-web\"};\n"));
        }
    }
}
