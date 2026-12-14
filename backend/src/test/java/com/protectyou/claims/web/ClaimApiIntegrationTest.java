package com.protectyou.claims.web;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.protectyou.claims.domain.*;
import com.protectyou.claims.repo.*;
import com.protectyou.claims.service.OutboxDispatcher;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:claimstest;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "app.outbox.enabled=false",
        "app.repairer-gateway.failure-rate=0",
        "app.repairer-gateway.latency-ms=0",
        "app.storage-dir=${java.io.tmpdir}/claims-workbench-test-uploads"})
class ClaimApiIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired PolicyRepository policies;
    @Autowired AdjusterRepository adjusters;
    @Autowired RepairerRepository repairers;
    @Autowired OutboxDispatcher dispatcher;
    @Autowired ClaimMessageRepository messageRepo;

    Adjuster junior;   // low authority
    Adjuster senior;   // high authority
    Policy policy;
    Repairer repairer;
    static int counter = 0;

    @BeforeEach
    void setUp() {
        int n = ++counter;
        junior = adjusters.save(new Adjuster("Junior " + n, "j" + n + "@t.example", "SG", new BigDecimal("1000")));
        senior = adjusters.save(new Adjuster("Senior " + n, "s" + n + "@t.example", "SG", new BigDecimal("1000000")));
        policy = policies.save(new Policy("POL-T-" + n, "Holder", ClaimType.MOTOR, "SG", "SGD", new BigDecimal("80000"),
                new BigDecimal("500"), LocalDate.now().minusMonths(3), LocalDate.now().plusMonths(9)));
        repairer = repairers.save(new Repairer("Test Garage " + n, "g" + n + "@t.example", "SG", ClaimType.MOTOR));
    }

    private JsonNode createClaim(Adjuster actor) throws Exception {
        String body = """
                {"policyNumber":"%s","claimantName":"Jane Doe","claimantEmail":"jane@example.com","type":"MOTOR",
                 "lossDate":"%s","lossLocation":"PIE","description":"Rear-ended at traffic lights","priority":"HIGH"}
                """.formatted(policy.getPolicyNumber(), LocalDate.now().minusDays(2));
        MvcResult r = mvc.perform(post("/api/claims").header("X-Adjuster-Id", actor.getId())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        return json.readTree(r.getResponse().getContentAsString());
    }

    private MvcResult transition(long claimId, Adjuster actor, String to, long version, String extra, int expectedStatus) throws Exception {
        String body = "{\"to\":\"%s\",\"expectedVersion\":%d%s}".formatted(to, version, extra);
        return mvc.perform(post("/api/claims/" + claimId + "/transition").header("X-Adjuster-Id", actor.getId())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().is(expectedStatus)).andReturn();
    }

    private JsonNode read(MvcResult r) throws Exception { return json.readTree(r.getResponse().getContentAsString()); }

    @Test
    void createsClaimAndExposesAllowedTransitions() throws Exception {
        JsonNode c = createClaim(junior);
        assertEquals("NEW", c.at("/summary/status").asText());
        assertTrue(c.at("/summary/claimNumber").asText().startsWith("CLM-"));
        assertEquals(junior.getId(), c.at("/summary/assignee/id").asLong());
        assertTrue(c.at("/allowedTransitions").toString().contains("UNDER_REVIEW"));
        assertEquals("CLAIM_CREATED", c.at("/events/0/type").asText());
    }

    @Test
    void rejectsClaimOutsidePolicyPeriodWithBusinessRuleCode() throws Exception {
        String body = """
                {"policyNumber":"%s","claimantName":"Jane","type":"MOTOR","lossDate":"%s","description":"Old accident long ago"}
                """.formatted(policy.getPolicyNumber(), LocalDate.now().minusYears(2));
        mvc.perform(post("/api/claims").header("X-Adjuster-Id", junior.getId())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("LOSS_OUTSIDE_COVER"));
    }

    @Test
    void validationErrorsAreFieldLevelProblemJson() throws Exception {
        mvc.perform(post("/api/claims").header("X-Adjuster-Id", junior.getId())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"policyNumber\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fields.policyNumber").exists());
    }

    @Test
    void missingActorIsRejected() throws Exception {
        mvc.perform(post("/api/claims").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void staleVersionIsRejectedWithConflictAndCurrentVersion() throws Exception {
        JsonNode c = createClaim(senior);
        long id = c.at("/summary/id").asLong();
        long v = c.at("/summary/version").asLong();
        transition(id, senior, "UNDER_REVIEW", v, "", 200);
        // second writer still holds the old version
        MvcResult stale = transition(id, senior, "DENIED", v, ",\"reason\":\"Not covered by policy\"", 409);
        JsonNode p = read(stale);
        assertEquals("STALE_VERSION", p.get("code").asText());
        assertTrue(p.get("currentVersion").asLong() > v);
    }

    @Test
    void fullLifecycleReserveApproveSettleReleasesExposure() throws Exception {
        JsonNode c = createClaim(senior);
        long id = c.at("/summary/id").asLong();
        long v = c.at("/summary/version").asLong();

        v = read(transition(id, senior, "UNDER_REVIEW", v, "", 200)).at("/summary/version").asLong();
        // cannot approve before a reserve exists
        assertEquals("RESERVE_REQUIRED", read(transition(id, senior, "APPROVED", v, "", 422)).get("code").asText());

        MvcResult res = mvc.perform(put("/api/claims/" + id + "/reserve").header("X-Adjuster-Id", senior.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":5000,\"expectedVersion\":" + v + ",\"reason\":\"Garage estimate\"}"))
                .andExpect(status().isOk()).andReturn();
        v = read(res).at("/summary/version").asLong();
        assertEquals(0, new BigDecimal("5000").compareTo(read(res).at("/summary/outstandingExposure").decimalValue()));

        v = read(transition(id, senior, "APPROVED", v, "", 200)).at("/summary/version").asLong();
        // settlement above reserve is refused
        assertEquals("SETTLEMENT_EXCEEDS_RESERVE",
                read(transition(id, senior, "SETTLED", v, ",\"settlementAmount\":9000", 422)).get("code").asText());
        JsonNode settled = read(transition(id, senior, "SETTLED", v, ",\"settlementAmount\":4200", 200));
        assertEquals("SETTLED", settled.at("/summary/status").asText());
        assertEquals(0, BigDecimal.ZERO.compareTo(settled.at("/summary/outstandingExposure").decimalValue()));
        assertEquals(0, new BigDecimal("4200").compareTo(settled.at("/summary/paidAmount").decimalValue()));
    }

    @Test
    void reserveAboveAdjusterAuthorityIsForbidden() throws Exception {
        JsonNode c = createClaim(junior);
        long id = c.at("/summary/id").asLong();
        long v = c.at("/summary/version").asLong();
        v = read(transition(id, junior, "UNDER_REVIEW", v, "", 200)).at("/summary/version").asLong();
        mvc.perform(put("/api/claims/" + id + "/reserve").header("X-Adjuster-Id", junior.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":999999,\"expectedVersion\":" + v + ",\"reason\":\"Total loss\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTHORITY_LIMIT_EXCEEDED"));
    }

    @Test
    void denialRequiresReason() throws Exception {
        JsonNode c = createClaim(senior);
        long id = c.at("/summary/id").asLong();
        long v = c.at("/summary/version").asLong();
        assertEquals("REASON_REQUIRED", read(transition(id, senior, "DENIED", v, "", 422)).get("code").asText());
    }

    @Test
    void notesDoNotInvalidateAnotherEditorsVersion() throws Exception {
        JsonNode c = createClaim(senior);
        long id = c.at("/summary/id").asLong();
        long v = c.at("/summary/version").asLong();
        mvc.perform(post("/api/claims/" + id + "/notes").header("X-Adjuster-Id", junior.getId())
                .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"Called the claimant\"}")).andExpect(status().isOk());
        transition(id, senior, "UNDER_REVIEW", v, "", 200);   // still succeeds with the original version
    }

    @Test
    void messageIsQueuedIdempotentlyThenDelivered() throws Exception {
        JsonNode c = createClaim(senior);
        long id = c.at("/summary/id").asLong();
        String key = UUID.randomUUID().toString();
        String body = "{\"repairerId\":" + repairer.getId() + ",\"body\":\"Please send an estimate\"}";

        MvcResult first = mvc.perform(post("/api/claims/" + id + "/messages").header("X-Adjuster-Id", senior.getId())
                .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.status").value("QUEUED")).andReturn();
        MvcResult replay = mvc.perform(post("/api/claims/" + id + "/messages").header("X-Adjuster-Id", senior.getId())
                .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isAccepted()).andReturn();
        assertEquals(read(first).get("id").asLong(), read(replay).get("id").asLong(), "retry must not create a duplicate");

        dispatcher.dispatchDue();
        assertEquals(MessageStatus.SENT, messageRepo.findByIdempotencyKey(key).orElseThrow().getStatus());
        mvc.perform(get("/api/claims/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.messages[0].status").value("SENT"));
    }

    @Test
    void messageRequiresIdempotencyKey() throws Exception {
        JsonNode c = createClaim(senior);
        mvc.perform(post("/api/claims/" + c.at("/summary/id").asLong() + "/messages").header("X-Adjuster-Id", senior.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"repairerId\":" + repairer.getId() + ",\"body\":\"hi\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void documentUploadValidatesTypeAndDownloadsBack() throws Exception {
        JsonNode c = createClaim(senior);
        long id = c.at("/summary/id").asLong();
        MockMultipartFile pdf = new MockMultipartFile("file", "estimate.pdf", "application/pdf", "%PDF-1.4 hello".getBytes());
        MvcResult up = mvc.perform(multipart("/api/claims/" + id + "/documents").file(pdf).param("category", "ESTIMATE")
                .header("X-Adjuster-Id", senior.getId())).andExpect(status().isCreated()).andReturn();
        long docId = read(up).get("id").asLong();
        mvc.perform(get("/api/claims/" + id + "/documents/" + docId + "/content")).andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));

        MockMultipartFile exe = new MockMultipartFile("file", "evil.exe", "application/x-msdownload", "MZ".getBytes());
        mvc.perform(multipart("/api/claims/" + id + "/documents").file(exe).header("X-Adjuster-Id", senior.getId()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("UNSUPPORTED_TYPE"));
        MockMultipartFile fake = new MockMultipartFile("file", "fake.pdf", "application/pdf", "not a pdf".getBytes());
        mvc.perform(multipart("/api/claims/" + id + "/documents").file(fake).header("X-Adjuster-Id", senior.getId()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("CONTENT_MISMATCH"));
    }

    @Test
    void searchFiltersAndDashboardReportExposurePerCurrency() throws Exception {
        JsonNode c = createClaim(senior);
        long id = c.at("/summary/id").asLong();
        long v = c.at("/summary/version").asLong();
        v = read(transition(id, senior, "UNDER_REVIEW", v, "", 200)).at("/summary/version").asLong();
        mvc.perform(put("/api/claims/" + id + "/reserve").header("X-Adjuster-Id", senior.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":7777,\"expectedVersion\":" + v + ",\"reason\":\"Initial estimate\"}")).andExpect(status().isOk());

        mvc.perform(get("/api/claims").param("assigneeId", String.valueOf(senior.getId())).param("status", "UNDER_REVIEW"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(1));
        mvc.perform(get("/api/claims").param("q", c.at("/summary/claimNumber").asText()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value(id));

        MvcResult dash = mvc.perform(get("/api/dashboard").param("adjusterId", String.valueOf(senior.getId())))
                .andExpect(status().isOk()).andReturn();
        JsonNode d = read(dash);
        assertEquals("MINE", d.get("scope").asText());
        assertEquals(1, d.get("openClaims").asInt());
        assertEquals("SGD", d.at("/exposure/0/currency").asText());
        assertEquals(0, new BigDecimal("7777").compareTo(d.at("/exposure/0/outstanding").decimalValue()));
    }

    @Test
    void unknownClaimIs404ProblemJson() throws Exception {
        mvc.perform(get("/api/claims/99999999")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}
