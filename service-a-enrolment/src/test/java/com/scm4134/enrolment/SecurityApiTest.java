package com.scm4134.enrolment;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SecurityApiTest extends IntegrationTestBase {

    private static final String URL_ID = "any-id";

    private final String user = JwtTestSupport.userToken();
    private final String admin = JwtTestSupport.adminToken();

    @BeforeEach
    void stubReserve() {
        when(capacityClient.reserve(anyString(), anyString(), anyInt())).thenReturn(4000);
    }

    @Test
    void missingTokenIs401() throws Exception {
        getEnrolment(null, URL_ID).andExpect(status().isUnauthorized());
        postEnrolment(null, createBody("TEAM-A", "CS101", 1)).andExpect(status().isUnauthorized());
    }

    @Test
    void malformedTokenIs401() throws Exception {
        getEnrolment("not.a.jwt", URL_ID).andExpect(status().isUnauthorized());
    }

    @Test
    void expiredTokenIs401() throws Exception {
        String expired = JwtTestSupport.token("ADMIN", Duration.ofMinutes(-10),
                JwtTestSupport.ISSUER, JwtTestSupport.AUDIENCE, JwtTestSupport.SECRET);
        getEnrolment(expired, URL_ID).andExpect(status().isUnauthorized());
    }

    @Test
    void tokenSignedWithAnotherKeyIs401() throws Exception {
        String forged = JwtTestSupport.token("ADMIN", Duration.ofMinutes(10),
                JwtTestSupport.ISSUER, JwtTestSupport.AUDIENCE, "another-secret-another-secret-another-secret");
        getEnrolment(forged, URL_ID).andExpect(status().isUnauthorized());
    }

    @Test
    void wrongIssuerIs401() throws Exception {
        String token = JwtTestSupport.token("ADMIN", Duration.ofMinutes(10),
                "https://evil.example.com", JwtTestSupport.AUDIENCE, JwtTestSupport.SECRET);
        getEnrolment(token, URL_ID).andExpect(status().isUnauthorized());
    }

    @Test
    void wrongAudienceIs401() throws Exception {
        String token = JwtTestSupport.token("ADMIN", Duration.ofMinutes(10),
                JwtTestSupport.ISSUER, "other-api", JwtTestSupport.SECRET);
        getEnrolment(token, URL_ID).andExpect(status().isUnauthorized());
    }

    @Test
    void normalUserCanCreateAndRead() throws Exception {
        String id = createEnrolment("TEAM-A", "CS101", 2);
        getEnrolment(user, id).andExpect(status().isOk());
    }

    @Test
    void normalUserGets403OnPutAndDeleteAndStateIsUnchanged() throws Exception {
        String id = createEnrolment("TEAM-A", "CS101", 2);

        putEnrolment(user, id, "{\"seats\":3}").andExpect(status().isForbidden());
        deleteEnrolment(user, id).andExpect(status().isForbidden());

        verify(capacityClient, never()).adjust(anyString(), anyInt());
        verify(capacityClient, never()).release(anyString());
        getEnrolment(user, id).andExpect(jsonPath("$.seats").value(2)).andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void adminCanPutAndDelete() throws Exception {
        when(capacityClient.adjust(anyString(), anyInt())).thenReturn(3999);
        when(capacityClient.release(anyString())).thenReturn(4002);
        String id = createEnrolment("TEAM-A", "CS101", 2);

        putEnrolment(admin, id, "{\"seats\":3}").andExpect(status().isOk());
        deleteEnrolment(admin, id).andExpect(status().isOk());
    }

    @Test
    void resetIsAdminOnly() throws Exception {
        mockMvc.perform(post("/api/admin/reset").header(AUTHORIZATION, "Bearer " + user))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/reset").header(AUTHORIZATION, "Bearer " + admin))
                .andExpect(status().isNoContent());
    }
}