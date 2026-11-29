package com.entry.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.entry.TestcontainersConfiguration;
import com.entry.support.ApiTestSupport;
import com.entry.support.TestInbox;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** Email verification gate, resend limits, and the forgot / reset password flow. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EmailVerificationIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Test
    void unverifiedUserIsLimitedUntilTheLinkIsOpened() throws Exception {
        String email = uniqueEmail();
        MvcResult reg = registerAdmin(email);
        String bearer = "Bearer " + JsonPath.read(reg.getResponse().getContentAsString(), "$.accessToken");

        // Own profile works (for the "check your email" screen), the app does not
        mvc.perform(get("/api/users/me").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailVerified").value(false));
        mvc.perform(get("/api/posts").header("Authorization", bearer))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"));
        mvc.perform(get("/api/admin/members").header("Authorization", bearer))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"));

        TestInbox.Email first = TestInbox.awaitEmails(email, 1).getFirst();
        assertThat(first.text()).contains("Ana").contains("/verify-email?token=");

        // Resending right away is rate limited
        mvc.perform(post("/api/users/me/verification-email").header("Authorization", bearer))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RESEND_TOO_SOON"));

        verify("not-a-real-token").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));

        // Opening the link works without being logged in, and the same access token now passes
        String token = TestInbox.awaitToken(email, 1);
        verify(token).andExpect(status().isNoContent());
        mvc.perform(get("/api/posts").header("Authorization", bearer)).andExpect(status().isOk());
        mvc.perform(get("/api/users/me").header("Authorization", bearer))
                .andExpect(jsonPath("$.emailVerified").value(true));

        // A link works once; resending after verification is a no-op
        verify(token).andExpect(status().isBadRequest());
        mvc.perform(post("/api/users/me/verification-email").header("Authorization", bearer))
                .andExpect(status().isNoContent());
        Thread.sleep(200);
        assertThat(TestInbox.emailsTo(email)).hasSize(1);
    }

    @Test
    void forgotAndResetPassword() throws Exception {
        String email = uniqueEmail();
        Cookie session = registerAdmin(email).getResponse().getCookie("refresh_token");
        TestInbox.awaitEmails(email, 1); // verification email

        // Unknown address: same answer, nothing sent
        forgot("nobody-" + UUID.randomUUID() + "@example.com").andExpect(status().isNoContent());

        forgot(email.toUpperCase()).andExpect(status().isNoContent());
        String resetToken = TestInbox.awaitToken(email, 2);
        assertThat(TestInbox.emailsTo(email).getLast().text()).contains("/reset-password?token=");

        // A second request inside the cooldown does not send another email
        forgot(email).andExpect(status().isNoContent());
        Thread.sleep(200);
        assertThat(TestInbox.emailsTo(email)).hasSize(2);

        reset(resetToken, "short").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        reset(resetToken, "brand-new-password").andExpect(status().isNoContent());
        reset(resetToken, "another-password").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));

        // Old sessions are gone, old password fails, new one works; resetting also confirmed the email
        mvc.perform(post("/api/auth/refresh").cookie(session)).andExpect(status().isUnauthorized());
        login(email, "password123").andExpect(status().isUnauthorized());
        login(email, "brand-new-password").andExpect(status().isOk())
                .andExpect(jsonPath("$.user.emailVerified").value(true));
    }

    @Test
    void verificationLinkCannotResetPassword() throws Exception {
        String email = uniqueEmail();
        registerAdmin(email);
        reset(TestInbox.awaitToken(email, 1), "brand-new-password").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
    }

    private MvcResult registerAdmin(String email) throws Exception {
        return mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email": "%s", "password": "password123", "firstName": "Ana", "lastName": "Petrovic",
                         "floor": "2", "apartment": "7",
                         %s}""".formatted(email, ApiTestSupport.newEntranceJson("Entrance 9", "Mail Street", "1", "",
                        "City-" + UUID.randomUUID()))))
                .andExpect(status().isCreated())
                .andReturn();
    }

    private ResultActions verify(String token) throws Exception {
        return postJson("/api/auth/verify-email", "{\"token\": \"" + token + "\"}");
    }

    private ResultActions forgot(String email) throws Exception {
        return postJson("/api/auth/forgot-password", "{\"email\": \"" + email + "\"}");
    }

    private ResultActions reset(String token, String password) throws Exception {
        return postJson("/api/auth/reset-password",
                "{\"token\": \"" + token + "\", \"password\": \"" + password + "\"}");
    }

    private ResultActions login(String email, String password) throws Exception {
        return postJson("/api/auth/login", "{\"email\": \"" + email + "\", \"password\": \"" + password + "\"}");
    }

    private ResultActions postJson(String path, String json) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String uniqueEmail() {
        return "mail-" + UUID.randomUUID() + "@example.com";
    }
}
