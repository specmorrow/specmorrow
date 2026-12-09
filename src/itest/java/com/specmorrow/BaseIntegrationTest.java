package com.specmorrow;

import java.time.Instant;
import java.util.UUID;

import com.specmorrow.openspec.entity.ChangeProposal;
import com.specmorrow.openspec.repository.ChangeProposalRepository;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.repository.ProjectRepository;
import com.specmorrow.review.entity.ChangeRequestThread;
import com.specmorrow.review.repository.ChangeRequestThreadRepository;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.util.MultiValueMap;
import org.wiremock.spring.ConfigureWireMock;
import org.wiremock.spring.EnableWireMock;
import tools.jackson.databind.json.JsonMapper;

import static com.github.tomakehurst.wiremock.client.WireMock.configureFor;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

@ActiveProfiles("itest")
@AutoConfigureMockMvc
@EnableWireMock(@ConfigureWireMock(filesUnderClasspath = "wiremock"))
@SpringBootTest
public abstract class BaseIntegrationTest {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JsonMapper jsonMapper;

    @Autowired
    private ChangeProposalRepository proposals;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ChangeRequestThreadRepository threadRepository;

    /** Records a sent proposal for {@code change} that answers the change request {@code threadRef}, as propose_change does. */
    protected void linkProposal(final String projectRef, final String change, final String threadRef) {
        final Project project = projectRepository.findByInternalRef(projectRef).orElseThrow();
        final ChangeRequestThread thread = threadRepository.findByInternalRefAndDeletedAtAfter(threadRef, Instant.now()).orElseThrow();
        final ChangeProposal proposal = proposals.save(new ChangeProposal(project, 1L, change, UUID.randomUUID().toString().replace("-", "") + "00000000000000000000000000000000", "proposer", thread.getId()));
        proposal.opened(1 + Math.abs(UUID.randomUUID().getLeastSignificantBits() % 1_000_000));
        proposals.save(proposal);
    }

    @BeforeEach
    protected void configureWireMock(@Value("${wiremock.server.port}") final int port) {
        configureFor(port);
    }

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

    protected ProjectApiTestClient projects() {
        return new ProjectApiTestClient(mockMvc, jsonMapper, this::token);
    }

    protected OpenSpecApiTestClient openSpecs() {
        return new OpenSpecApiTestClient(mockMvc, jsonMapper, this::token);
    }

    protected AccountApiTestClient accounts() {
        return new AccountApiTestClient(mockMvc, jsonMapper, this::token);
    }

    protected JwtRequestPostProcessor token(final String subject, final boolean administrator) {
        final JwtRequestPostProcessor request = jwt().jwt(token -> token.subject(subject));
        return administrator
                ? request.authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))
                : request;
    }

    protected String subject() {
        return "subject-" + UUID.randomUUID();
    }
}
