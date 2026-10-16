package com.specmorrow;

import java.util.function.BiFunction;

import com.specmorrow.dto.CreateAccountRequest;
import com.specmorrow.dto.UpdateAccountRequest;
import com.specmorrow.dto.UpdateOwnProfileRequest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Named MockMvc request helpers for account API integration tests. */
public final class AccountApiTestClient {
    private final MockMvc mockMvc;
    private final JsonMapper jsonMapper;
    private final BiFunction<String, Boolean, JwtRequestPostProcessor> token;

    public AccountApiTestClient(
            final MockMvc mockMvc,
            final JsonMapper jsonMapper,
            final BiFunction<String, Boolean, JwtRequestPostProcessor> token) {
        this.mockMvc = mockMvc;
        this.jsonMapper = jsonMapper;
        this.token = token;
    }

    public ResultActions listAccounts(final String subject, final boolean administrator)
            throws Exception {
        return mockMvc.perform(get("/api/accounts").with(token.apply(subject, administrator)));
    }

    public ResultActions createAccount(
            final CreateAccountRequest request, final String subject, final boolean administrator)
            throws Exception {
        return mockMvc.perform(
                post("/api/accounts")
                        .with(token.apply(subject, administrator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)));
    }

    public ResultActions updateAccount(
            final UpdateAccountRequest request, final String subject, final boolean administrator)
            throws Exception {
        return mockMvc.perform(
                patch("/api/accounts/update")
                        .with(token.apply(subject, administrator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)));
    }

    public ResultActions getMyAccount(final String subject) throws Exception {
        return mockMvc.perform(get("/api/accounts/me").with(token.apply(subject, false)));
    }

    public ResultActions getMyAccountWithoutAuthentication() throws Exception {
        return mockMvc.perform(get("/api/accounts/me"));
    }

    public ResultActions updateMyAccount(
            final UpdateOwnProfileRequest request, final String subject) throws Exception {
        return mockMvc.perform(
                patch("/api/accounts/me")
                        .with(token.apply(subject, false))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)));
    }
}
