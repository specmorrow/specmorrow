package com.specmorrow;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.util.MultiValueMap;
import tools.jackson.databind.json.JsonMapper;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

@ActiveProfiles("itest")
@AutoConfigureMockMvc
@SpringBootTest
public abstract class BaseIntegrationTest {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JsonMapper jsonMapper;

    protected ResultActions execute(
            final String url,
            final HttpMethod method,
            final MultiValueMap<String, String> parameters,
            final Object content)
            throws Exception {
        final MockHttpServletRequestBuilder builder =
                request(method, url).accept(APPLICATION_JSON).contentType(APPLICATION_JSON);

        if (parameters != null) {
            builder.params(parameters);
        }
        if (content != null) {
            builder.content(content.toString());
        }
        return mockMvc.perform(builder);
    }
}
