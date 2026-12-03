package com.marlowefinch.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** The JSON API through MockMvc, plus one real HTTP call to observe the error path. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("demo")
class DashboardControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private TestRestTemplate http;

    @Test
    void healthReportsUpAndTheFixedToday() throws Exception {
        mvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.today").value("2026-09-21"));
    }

    @Test
    void kpisDefaultToTheLast30DaysEndingToday() throws Exception {
        mvc.perform(get("/api/kpis"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.from").value("2026-08-22"))
                .andExpect(jsonPath("$.to").value("2026-09-21"))
                .andExpect(jsonPath("$.onTimeRate").value(0.937))
                .andExpect(jsonPath("$.openTickets").value(114))
                .andExpect(jsonPath("$.revenue").value(360095.5))
                .andExpect(jsonPath("$.orders").value(624));
    }

    @Test
    void kpisAcceptAnExplicitRange() throws Exception {
        mvc.perform(get("/api/kpis").param("from", "2026-07-01").param("to", "2026-07-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.from").value("2026-07-01"))
                .andExpect(jsonPath("$.to").value("2026-07-31"))
                .andExpect(jsonPath("$.orders").value(679))
                .andExpect(jsonPath("$.revenue").value(480209.5));
    }

    @Test
    void onTimeReturnsOneRowPerCarrier() throws Exception {
        mvc.perform(get("/api/deliveries/on-time"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)))
                .andExpect(jsonPath("$[1].carrier").value("Kessler Logistics"))
                .andExpect(jsonPath("$[1].delivered").value(265))
                .andExpect(jsonPath("$[1].onTime").value(238))
                .andExpect(jsonPath("$[1].rate").value(0.8981));
    }

    @Test
    void lateReturnsOrderCarrierDatesAndDaysLateAndRespectsTheLimit() throws Exception {
        mvc.perform(get("/api/deliveries/late").param("from", "2026-09-14").param("to", "2026-09-21").param("limit", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].orderRef").isString())
                .andExpect(jsonPath("$[0].carrier").isString())
                .andExpect(jsonPath("$[0].promisedDate").isString())
                .andExpect(jsonPath("$[0].deliveredDate").isString())
                .andExpect(jsonPath("$[0].daysLate").isNumber());
    }

    @Test
    void lateWithFromAfterToIsRejectedWith400() throws Exception {
        mvc.perform(get("/api/deliveries/late").param("from", "2026-09-21").param("to", "2026-09-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasSize(1)))
                .andExpect(jsonPath("$.errors[0]").value("from must be on or before to"));
    }

    @Test
    void ticketsByCategoryReturnsOpenAndTotalPerCategory() throws Exception {
        mvc.perform(get("/api/tickets/by-category"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)))
                .andExpect(jsonPath("$[0].category").value("Delivery delay"))
                .andExpect(jsonPath("$[0].open").value(41))
                .andExpect(jsonPath("$[0].total").value(90));
    }

    @Test
    void vendorsIncludeDaysUntilContractEndAndTheNoticeWindowFlag() throws Exception {
        mvc.perform(get("/api/vendors"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(8)))
                .andExpect(jsonPath("$[0].name").value("Volta Parts GmbH"))
                .andExpect(jsonPath("$[0].contractEnd").value("2026-10-15"))
                .andExpect(jsonPath("$[0].noticeDays").value(30))
                .andExpect(jsonPath("$[0].daysUntilContractEnd").value(24))
                .andExpect(jsonPath("$[0].inNoticeWindow").value(true))
                .andExpect(jsonPath("$[7].inNoticeWindow").value(false));
    }

    /**
     * TODO-232: a malformed date is now a 400 with a JSON errors body (it used to be a 500).
     * A real HTTP call is used here so the whole servlet error path is exercised.
     */
    @Test
    void malformedFromIsA400WithAJsonErrorsBody() {
        ResponseEntity<String> response = http.getForEntity("/api/kpis?from=next-tuesday", String.class);
        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getHeaders().getContentType()).isNotNull();
        assertThat(response.getHeaders().getContentType().isCompatibleWith(MediaType.APPLICATION_JSON)).isTrue();
        assertThat(response.getBody()).contains("\"errors\"");
        assertThat(response.getBody()).contains("from must be an ISO date (YYYY-MM-DD)");
    }

    // ---- TODO-232 validation, all four endpoints ----

    private static final String[] DATE_ENDPOINTS = {
        "/api/kpis", "/api/deliveries/on-time", "/api/deliveries/late", "/api/tickets/by-category"
    };

    private static final String FROM_MSG = "from must be an ISO date (YYYY-MM-DD)";
    private static final String TO_MSG = "to must be an ISO date (YYYY-MM-DD)";
    private static final String ORDER_MSG = "from must be on or before to";
    private static final String SPAN_MSG = "the range must span at most 366 days";
    private static final String LIMIT_MSG = "limit must be an integer between 1 and 500";

    @Test
    void malformedFromIsRejectedOnEveryEndpoint() throws Exception {
        for (String url : DATE_ENDPOINTS) {
            mvc.perform(get(url).param("from", "next-tuesday"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors", hasSize(1)))
                    .andExpect(jsonPath("$.errors[0]").value(FROM_MSG));
        }
    }

    @Test
    void malformedToIsRejectedOnEveryEndpoint() throws Exception {
        for (String url : DATE_ENDPOINTS) {
            mvc.perform(get(url).param("to", "2026-13-45"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors", hasSize(1)))
                    .andExpect(jsonPath("$.errors[0]").value(TO_MSG));
        }
    }

    @Test
    void fromAfterToIsRejectedOnEveryEndpoint() throws Exception {
        for (String url : DATE_ENDPOINTS) {
            mvc.perform(get(url).param("from", "2026-09-21").param("to", "2026-09-01"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors", hasSize(1)))
                    .andExpect(jsonPath("$.errors[0]").value(ORDER_MSG));
        }
    }

    @Test
    void aRangeOf367DaysIsRejectedOnEveryEndpoint() throws Exception {
        for (String url : DATE_ENDPOINTS) {
            mvc.perform(get(url).param("from", "2025-09-19").param("to", "2026-09-21"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors", hasSize(1)))
                    .andExpect(jsonPath("$.errors[0]").value(SPAN_MSG));
        }
    }

    @Test
    void aRangeOf366DaysIsAcceptedOnEveryEndpoint() throws Exception {
        for (String url : DATE_ENDPOINTS) {
            mvc.perform(get(url).param("from", "2025-09-20").param("to", "2026-09-21"))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void limitZeroIsRejectedOnLate() throws Exception {
        mvc.perform(get("/api/deliveries/late").param("limit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasSize(1)))
                .andExpect(jsonPath("$.errors[0]").value(LIMIT_MSG));
    }

    @Test
    void limit501IsRejectedOnLate() throws Exception {
        mvc.perform(get("/api/deliveries/late").param("limit", "501"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasSize(1)))
                .andExpect(jsonPath("$.errors[0]").value(LIMIT_MSG));
    }

    @Test
    void nonNumericLimitIsRejectedOnLate() throws Exception {
        mvc.perform(get("/api/deliveries/late").param("limit", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasSize(1)))
                .andExpect(jsonPath("$.errors[0]").value(LIMIT_MSG));
    }

    @Test
    void aLimitBeyondIntRangeIsRejectedOnLate() throws Exception {
        mvc.perform(get("/api/deliveries/late").param("limit", "99999999999"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0]").value(LIMIT_MSG));
    }

    @Test
    void limitBoundariesOneAndFiveHundredAreAccepted() throws Exception {
        mvc.perform(get("/api/deliveries/late").param("limit", "1"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/deliveries/late").param("limit", "500"))
                .andExpect(status().isOk());
    }

    @Test
    void severalProblemsAtOnceGiveSeveralErrors() throws Exception {
        mvc.perform(get("/api/deliveries/late")
                        .param("from", "bad").param("to", "bad").param("limit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasSize(3)))
                .andExpect(jsonPath("$.errors[0]").value(TO_MSG))
                .andExpect(jsonPath("$.errors[1]").value(FROM_MSG))
                .andExpect(jsonPath("$.errors[2]").value(LIMIT_MSG));
    }

    @Test
    void aBadDateAndABadLimitAreReportedTogetherOnLate() throws Exception {
        mvc.perform(get("/api/deliveries/late").param("from", "next-tuesday").param("limit", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasSize(2)))
                .andExpect(jsonPath("$.errors[0]").value(FROM_MSG))
                .andExpect(jsonPath("$.errors[1]").value(LIMIT_MSG));
    }

    @Test
    void requestsWithNoParametersStillReturn200() throws Exception {
        for (String url : DATE_ENDPOINTS) {
            mvc.perform(get(url)).andExpect(status().isOk());
        }
    }

    @Test
    void theErrorResponseIsJson() throws Exception {
        for (String url : DATE_ENDPOINTS) {
            mvc.perform(get(url).param("from", "next-tuesday"))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
        }
    }
}
