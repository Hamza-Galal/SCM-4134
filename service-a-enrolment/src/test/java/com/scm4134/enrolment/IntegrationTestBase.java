package com.scm4134.enrolment;

import com.jayway.jsonpath.JsonPath;
import com.scm4134.enrolment.client.CapacityClient;
import com.scm4134.enrolment.service.EnrolmentService;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;


@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
abstract class IntegrationTestBase {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    private EnrolmentService enrolmentService;

    @LocalServerPort
    protected int port;

    @MockBean
    protected CapacityClient capacityClient;

    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
        registry.add("scm.security.jwt.secret", () -> JwtTestSupport.SECRET);
    }

    @BeforeEach
    void resetEnrolments() {
        enrolmentService.reset();
    }

    protected static String createBody(String teamId, String courseId, int seats) {
        return "{\"teamId\":\"%s\",\"courseId\":\"%s\",\"resourceId\":\"4134-R1\",\"seats\":%d}"
                .formatted(teamId, courseId, seats);
    }

    private static MockHttpServletRequestBuilder withToken(MockHttpServletRequestBuilder builder, String token) {
        if (token != null) {
            builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return builder;
    }

    protected ResultActions postEnrolment(String token, String body) throws Exception {
        return mockMvc.perform(withToken(post("/api/enrolments"), token)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    protected ResultActions getEnrolment(String token, String id) throws Exception {
        return mockMvc.perform(withToken(get("/api/enrolments/" + id), token));
    }

    protected ResultActions putEnrolment(String token, String id, String body) throws Exception {
        return mockMvc.perform(withToken(put("/api/enrolments/" + id), token)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    protected ResultActions deleteEnrolment(String token, String id) throws Exception {
        return mockMvc.perform(withToken(delete("/api/enrolments/" + id), token));
    }

    protected String createEnrolment(String teamId, String courseId, int seats) throws Exception {
        MvcResult result = postEnrolment(JwtTestSupport.userToken(), createBody(teamId, courseId, seats))
                .andExpect(status().isCreated()).andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }
}