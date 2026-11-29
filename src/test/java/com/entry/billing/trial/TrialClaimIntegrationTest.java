package com.entry.billing.trial;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.hamcrest.Matchers.nullValue;

import com.entry.TestcontainersConfiguration;
import com.entry.billing.StripeGateway;
import com.entry.support.ApiTestSupport;
import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** One free trial per building entrance and per person, decided when the admin confirms their email. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = {
        "app.billing.stripe-secret-key=sk_test_dummy",
        "app.billing.stripe-price-id=price_dummy",
        "app.billing.stripe-webhook-secret=whsec_dummy",
        "app.billing.trial-days=30"})
class TrialClaimIntegrationTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    StripeGateway stripe;

    /** Each test uses its own (Latin-script) city so tests never share a claim. */
    private final String city = "Grad" + UUID.randomUUID().toString().replaceAll("[^a-f]", "");

    @Test
    void sameAddressInAnotherSpellingGetsNoTrial() throws Exception {
        String first = confirmedAdmin(uniqueEmail(), "Beogradska", "12", "");
        expectTrial(first);

        // Cyrillic street, "ul." prefix, explicit entrance 1: the same entrance
        String second = confirmedAdmin(uniqueEmail(), "ул. Београдска", "12", "Ulaz 1");
        expectDenied(second, "ADDRESS_USED");
        mvc.perform(post("/api/posts").header("Authorization", second).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\": \"hello\"}"))
                .andExpect(status().isPaymentRequired());

        // Another entrance of the same building is its own customer
        expectTrial(confirmedAdmin(uniqueEmail(), "Beogradska", "12", "2"));
    }

    @Test
    void samePersonGetsOneTrialAndTheRefusedAddressStaysFree() throws Exception {
        String mailbox = "p" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        expectTrial(confirmedAdmin(mailbox + "@gmail.com", "Prva", "1", ""));

        // Gmail ignores dots and +tags: same person, at a new address
        String dotted = mailbox.charAt(0) + "." + mailbox.substring(1) + "+again@googlemail.com";
        expectDenied(confirmedAdmin(dotted, "Druga", "2", ""), "PERSON_USED");

        // Nobody got a trial at "Druga 2", so a different person still can
        expectTrial(confirmedAdmin(uniqueEmail(), "Druga", "2", ""));
    }

    @Test
    void unconfirmedSignUpClaimsNothing() throws Exception {
        register(uniqueEmail(), "Treca", "3", "").andExpect(status().isCreated()); // never confirmed
        expectTrial(confirmedAdmin(uniqueEmail(), "Treca", "3", ""));
    }

    /** @return the bearer header of a new admin whose email is confirmed */
    private String confirmedAdmin(String email, String street, String number, String entrance) throws Exception {
        String body = register(email, street, number, entrance).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        ApiTestSupport.verifyEmail(mvc, email);
        return "Bearer " + JsonPath.read(body, "$.accessToken");
    }

    private ResultActions register(String email, String street, String number, String entrance) throws Exception {
        return mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"email": "%s", "password": "password123", "firstName": "Ana", "lastName": "Petrovic",
                 "floor": "1", "apartment": "1", %s}""".formatted(email,
                ApiTestSupport.newEntranceJson("Ulaz", street, number, entrance, city))));
    }

    private void expectTrial(String bearer) throws Exception {
        mvc.perform(get("/api/billing").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("TRIAL"))
                .andExpect(jsonPath("$.trialDaysLeft").value(30))
                .andExpect(jsonPath("$.trialDeniedReason").value(nullValue()));
    }

    private void expectDenied(String bearer, String reason) throws Exception {
        mvc.perform(get("/api/billing").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("EXPIRED"))
                .andExpect(jsonPath("$.readOnly").value(true))
                .andExpect(jsonPath("$.canSubscribe").value(true))
                .andExpect(jsonPath("$.trialDeniedReason").value(reason));
    }

    private static String uniqueEmail() {
        return "trial-" + UUID.randomUUID() + "@example.com";
    }
}
