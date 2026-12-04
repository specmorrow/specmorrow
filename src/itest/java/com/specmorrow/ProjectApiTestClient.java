package com.specmorrow;

import java.util.function.BiFunction;

import com.jayway.jsonpath.JsonPath;
import com.specmorrow.dto.AddProjectMemberRequest;
import com.specmorrow.dto.CreateProjectRequest;
import com.specmorrow.dto.GitHubConnectionRequest;
import com.specmorrow.dto.UpdateProjectRequest;
import com.specmorrow.project.ProjectITestFixture;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Named MockMvc request helpers for project API integration tests. */
public final class ProjectApiTestClient {
    private final MockMvc mockMvc;
    private final JsonMapper jsonMapper;
    private final BiFunction<String, Boolean, JwtRequestPostProcessor> token;

    public ProjectApiTestClient(
            final MockMvc mockMvc,
            final JsonMapper jsonMapper,
            final BiFunction<String, Boolean, JwtRequestPostProcessor> token) {
        this.mockMvc = mockMvc;
        this.jsonMapper = jsonMapper;
        this.token = token;
    }

    public String createOwnedProject(final String owner) throws Exception {
        return createOwnedProject(owner, ProjectITestFixture.uniqueProjectRequest());
    }

    public String createOwnedProject(final String owner, final CreateProjectRequest request)
            throws Exception {
        final ResultActions response =
                createProject(request, owner, true).andExpect(status().isCreated());
        return JsonPath.read(
                response.andReturn().getResponse().getContentAsString(), "$.internalRef");
    }

    public ResultActions createProject(
            final CreateProjectRequest request, final String subject, final boolean administrator)
            throws Exception {
        return createProject(request, subject, administrator, null);
    }

    public ResultActions createProject(
            final CreateProjectRequest request,
            final String subject,
            final boolean administrator,
            final String idempotencyKey)
            throws Exception {
        final MockHttpServletRequestBuilder builder =
                post("/api/projects")
                        .with(token.apply(subject, administrator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request));
        if (idempotencyKey != null) {
            builder.header("Idempotency-Key", idempotencyKey);
        }
        return mockMvc.perform(builder);
    }

    public ResultActions createProjectWithoutAuthentication(final CreateProjectRequest request)
            throws Exception {
        return mockMvc.perform(
                post("/api/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)));
    }

    public ResultActions getGitHubConnection(final String ref, final String subject)
            throws Exception {
        return getGitHubConnection(ref, subject, false);
    }

    public ResultActions getGitHubConnection(
            final String ref, final String subject, final boolean administrator) throws Exception {
        return mockMvc.perform(
                get("/api/projects/{ref}/github", ref).with(token.apply(subject, administrator)));
    }

    public ResultActions listGitHubApps(final String ref, final String subject) throws Exception {
        return mockMvc.perform(
                get("/api/projects/{ref}/github/apps", ref).with(token.apply(subject, false)));
    }

    public ResultActions connectGitHubRepository(
            final String ref,
            final String subject,
            final boolean administrator,
            final GitHubConnectionRequest request,
            final String key)
            throws Exception {
        final MockHttpServletRequestBuilder builder =
                put("/api/projects/{ref}/github", ref)
                        .with(token.apply(subject, administrator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request));
        if (key != null) {
            builder.header("Idempotency-Key", key);
        }
        return mockMvc.perform(builder);
    }

    public ResultActions disconnectGitHubRepository(
            final String ref, final String subject, final boolean administrator, final String key)
            throws Exception {
        final MockHttpServletRequestBuilder builder =
                delete("/api/projects/{ref}/github", ref).with(token.apply(subject, administrator));
        if (key != null) {
            builder.header("Idempotency-Key", key);
        }
        return mockMvc.perform(builder);
    }

    public ResultActions getProject(
            final String ref, final String subject, final boolean administrator) throws Exception {
        return mockMvc.perform(
                get("/api/projects/{ref}", ref).with(token.apply(subject, administrator)));
    }

    public ResultActions updateProject(
            final String ref,
            final UpdateProjectRequest request,
            final String subject,
            final boolean administrator)
            throws Exception {
        return mockMvc.perform(
                put("/api/projects/{ref}", ref)
                        .with(token.apply(subject, administrator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)));
    }

    public ResultActions deleteProject(
            final String ref, final String subject, final boolean administrator) throws Exception {
        return deleteProject(ref, subject, administrator, null);
    }

    public ResultActions deleteProject(
            final String ref, final String subject, final boolean administrator, final String key)
            throws Exception {
        final MockHttpServletRequestBuilder builder =
                delete("/api/projects/{ref}", ref).with(token.apply(subject, administrator));
        if (key != null) {
            builder.header("Idempotency-Key", key);
        }
        return mockMvc.perform(builder);
    }

    public ResultActions deleteProjectWithoutAuthentication(final String ref) throws Exception {
        return mockMvc.perform(delete("/api/projects/{ref}", ref));
    }

    public ResultActions listProjects(final String subject) throws Exception {
        return listProjects(subject, false);
    }

    public ResultActions listProjects(final String subject, final boolean administrator)
            throws Exception {
        return mockMvc.perform(get("/api/projects").with(token.apply(subject, administrator)));
    }

    public ResultActions listProjectMembers(final String ref, final String subject)
            throws Exception {
        return listProjectMembers(ref, subject, false);
    }

    public ResultActions listProjectMembers(
            final String ref, final String subject, final boolean administrator) throws Exception {
        return mockMvc.perform(
                get("/api/projects/{ref}/members", ref).with(token.apply(subject, administrator)));
    }

    public ResultActions addProjectMember(
            final String ref,
            final String subject,
            final AddProjectMemberRequest request,
            final boolean administrator)
            throws Exception {
        return addProjectMember(ref, subject, request, administrator, null);
    }

    public ResultActions addProjectMember(
            final String ref,
            final String subject,
            final AddProjectMemberRequest request,
            final boolean administrator,
            final String idempotencyKey)
            throws Exception {
        final MockHttpServletRequestBuilder builder =
                post("/api/projects/{ref}/members", ref)
                        .with(token.apply(subject, administrator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request));
        if (idempotencyKey != null) {
            builder.header("Idempotency-Key", idempotencyKey);
        }
        return mockMvc.perform(builder);
    }

    public ResultActions removeProjectMember(
            final String ref,
            final String subject,
            final String memberSubject,
            final boolean administrator)
            throws Exception {
        return removeProjectMember(ref, subject, memberSubject, administrator, null);
    }

    public ResultActions removeProjectMember(
            final String ref,
            final String subject,
            final String memberSubject,
            final boolean administrator,
            final String idempotencyKey)
            throws Exception {
        final MockHttpServletRequestBuilder builder =
                delete("/api/projects/{ref}/members", ref)
                        .with(token.apply(subject, administrator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                jsonMapper.writeValueAsString(
                                        ProjectITestFixture.removeMemberRequest(memberSubject)));
        if (idempotencyKey != null) {
            builder.header("Idempotency-Key", idempotencyKey);
        }
        return mockMvc.perform(builder);
    }
}
