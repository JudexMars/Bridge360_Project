package bridge360;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.DriverManager;
import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HiringTest extends ApiTest {
    private static final String APPLICATIONS = "/vacancies/1/applications";
    private static final String CLOSE = "/vacancies/1/close";
    private static final String FIRST = "/applications/1";
    private static final String HISTORY = FIRST + "/history";
    private static final String CHECKLIST = FIRST + "/checklist";
    private static final String VISA = "{\"item_name\":\"виза\"}";

    @BeforeEach
    void prepare() throws Exception {
        seed();
    }

    private JsonNode propose(int candidate, int status) throws Exception {
        return post(RECRUITER, APPLICATIONS, "{\"candidate_id\":" + candidate + "}", status);
    }

    @Test
    void missingCandidateIdNamesTheFieldAndCreatesNoApplication() throws Exception {
        var result = post(RECRUITER, APPLICATIONS, "{}", 400);
        assertEquals("candidate_id is required", result.path("error").asText());
        assertTrue(get(C1, APPLICATIONS, 200).isEmpty());
    }

    @Test
    void proposalGivesOnlyTheOwnerAccessAndThePairIsUnique() throws Exception {
        get(C1, "/candidates/1", 403);
        var proposal = propose(1, 201);
        assertEquals(1, proposal.get("application_id").asLong());
        assertEquals("proposed", proposal.get("status").asText());
        var list = get(C1, APPLICATIONS, 200);
        assertEquals(1, list.size());
        assertEquals(proposal.get("application_id"), list.get(0).get("application_id"));
        assertEquals(proposal.get("status"), list.get(0).get("status"));
        assertEquals(get(C1, "/candidates/1", 200), list.get(0).get("candidate"));
        assertEquals(list, get(RECRUITER, APPLICATIONS, 200));
        get(C2, APPLICATIONS, 403);
        get(C2, "/candidates/1", 403);
        get(C2, HISTORY, 403);
        post(C2, FIRST + "/accept", "", 403);
        post(C2, FIRST + "/reject", "{\"reason\":\"x\"}", 403);
        post(RECRUITER, FIRST + "/accept", "", 403);
        post(C1, APPLICATIONS, "{\"candidate_id\":2}", 403);
        propose(1, 409);
        propose(99, 404);
        propose(0, 400);
        assertEquals(1, get(C1, HISTORY, 200).size());
        post(RECRUITER, "/vacancies/2/applications", "{\"candidate_id\":1}", 201);
        get(C2, "/candidates/1", 200);
        get(C2, HISTORY, 403);
        assertEquals(1, get(C1, APPLICATIONS, 200).size());
    }

    @Test
    void blankUnicodeReasonPreservesProposalAndAllowsRetry() throws Exception {
        propose(1, 201);
        var before = get(C1, HISTORY, 200);
        for (String space : List.of("\u00a0", "\u202f", " \u2007 ")) {
            post(C1, FIRST + "/reject", "{\"reason\":\"" + space + "\"}", 400);
        }
        assertEquals(before, get(C1, HISTORY, 200));
        assertEquals("proposed", get(C1, APPLICATIONS, 200).at("/0/status").asText());
        post(C1, FIRST + "/reject", "{\"reason\":\"\u00a0Нет опыта\u202f\"}", 200);
        var after = get(C1, HISTORY, 200);
        assertEquals(2, after.size());
        assertEquals("Нет опыта", after.at("/1/reason").asText());
    }

    @Test
    void rejectionIsTerminalWithReasonAndNoHistoryForErrors() throws Exception {
        propose(1, 201);
        post(C1, FIRST + "/confirm-offer", "", 409);
        post(RECRUITER, FIRST + "/start", "", 409);
        get(RECRUITER, CHECKLIST, 404);
        post(C1, FIRST + "/reject", "{\"reason\":\"  \"}", 400);
        post(C1, FIRST + "/reject", "{}", 400);
        assertEquals(1, get(C1, HISTORY, 200).size());
        var rejected = post(C1, FIRST + "/reject", "{\"reason\":\"Нет опыта\"}", 200);
        assertEquals("rejected", rejected.get("status").asText());
        post(C1, FIRST + "/accept", "", 409);
        propose(1, 409);
        var history = get(RECRUITER, HISTORY, 200);
        assertEquals(2, history.size());
        assertEquals("Нет опыта", history.get(1).get("reason").asText());
        assertEquals("company", history.get(1).get("actor_role").asText());
        assertEquals("proposed", history.get(1).get("from_status").asText());
        assertEquals("rejected", history.get(1).get("to_status").asText());
    }

    @Test
    void onlyTheOwnerCanConfirmAndOnlyTheRecruiterCanUpdateTheChecklist() throws Exception {
        post(RECRUITER, CLOSE, "", 409);
        propose(1, 201);
        propose(2, 201);
        post(C1, FIRST + "/accept", "{invalid", 400);
        post(C1, FIRST + "/accept", "{\"status\":\"started\"}", 400);
        post(C1, FIRST + "/accept", "", 200);
        get(RECRUITER, CHECKLIST, 404);
        post(RECRUITER, FIRST + "/confirm-offer", "", 403);
        post(C2, FIRST + "/confirm-offer", "", 403);
        post(C1, FIRST + "/confirm-offer", "", 200);
        post(C1, FIRST + "/confirm-offer", "", 409);
        var items = get(RECRUITER, CHECKLIST, 200);
        assertEquals(4, items.size());
        items.forEach(item -> assertFalse(item.get("completed").asBoolean()));
        get(C1, CHECKLIST, 403);
        call(C1, "PATCH", CHECKLIST, VISA, 403);
        call(RECRUITER, "PATCH", CHECKLIST, "{\"item_name\":\"unknown\"}", 404);
        post(RECRUITER, CLOSE, "", 409);
        post(C1, FIRST + "/start", "", 403);
        post(RECRUITER, FIRST + "/start", "", 200);
        post(RECRUITER, FIRST + "/start", "", 409);
        assertEquals("open", get(C1, "/vacancies/1", 200).get("status").asText());
    }

    @Test
    void closureFreezesOtherApplicationsButChecklistRemainsWritableAfterRestart() throws Exception {
        propose(1, 201);
        propose(2, 201);
        post(C1, FIRST + "/accept", "", 200);
        post(C1, FIRST + "/confirm-offer", "", 200);
        post(RECRUITER, FIRST + "/start", "", 200);
        post(C1, CLOSE, "", 403);
        assertEquals("closed", post(RECRUITER, CLOSE, "", 200).get("status").asText());
        post(RECRUITER, CLOSE, "", 409);
        post(C1, "/applications/2/accept", "", 409);
        propose(3, 409);
        get(RECRUITER, "/vacancies/1/matches", 409);
        var updated = call(RECRUITER, "PATCH", CHECKLIST, VISA, 200);
        assertEquals(updated, call(RECRUITER, "PATCH", CHECKLIST, VISA, 200));
        assertEquals(4, updated.size());
        assertEquals(1, updated.findValues("completed").stream().filter(JsonNode::asBoolean).count());

        stop();
        start();
        assertEquals(updated, get(RECRUITER, CHECKLIST, 200));
        var applications = get(C1, APPLICATIONS, 200);
        assertEquals(List.of("started", "proposed"), applications.findValuesAsText("status"));
        assertEquals(1, get(C1, "/applications/2/history", 200).size());
        assertEquals("closed", get(C1, "/vacancies/1", 200).path("status").asText());
        var log = get(C1, HISTORY, 200);
        assertEquals(List.of("proposed", "accepted", "offer_confirmed", "started"), log.findValuesAsText("to_status"));
        assertEquals(List.of("recruiter", "company", "company", "recruiter"), log.findValuesAsText("actor_role"));
        assertTrue(log.get(0).get("from_status").isNull());
        log.forEach(event -> assertDoesNotThrow(() -> OffsetDateTime.parse(event.get("changed_at").asText())));
    }

    @Test
    void duplicateChecklistItemIsAnInternalFailureAndRollsBackTheOffer() throws Exception {
        propose(1, 201);
        post(C1, FIRST + "/accept", "", 200);
        var before = get(C1, HISTORY, 200);
        try (var db = DriverManager.getConnection(jdbcUrl()); var sql = db.createStatement()) {
            sql.execute("INSERT INTO relocation_items(application_id, item_name) VALUES (1, 'виза')");
            post(C1, FIRST + "/confirm-offer", "", 500);
            assertEquals(before, get(C1, HISTORY, 200));
            assertEquals("accepted", get(C1, APPLICATIONS, 200).get(0).get("status").asText());
            try (var rows = sql.executeQuery("SELECT item_name FROM relocation_items")) {
                assertTrue(rows.next());
                assertEquals("виза", rows.getString(1));
                assertFalse(rows.next());
            }
        }
    }

    @Test
    void failureDuringChecklistInsertLeavesTheOfferAcceptedAndRetryable() throws Exception {
        propose(1, 201);
        post(C1, FIRST + "/accept", "", 200);
        var before = get(C1, HISTORY, 200);
        try (var db = DriverManager.getConnection(jdbcUrl()); var sql = db.createStatement()) {
            sql.execute("ALTER TABLE relocation_items ADD CONSTRAINT fail_visa CHECK (item_name <> 'виза')");
            post(C1, FIRST + "/confirm-offer", "", 500);
            assertEquals(before, get(C1, HISTORY, 200));
            assertEquals("accepted", get(C1, APPLICATIONS, 200).get(0).get("status").asText());
            get(RECRUITER, CHECKLIST, 404);
            sql.execute("ALTER TABLE relocation_items DROP CONSTRAINT fail_visa");
        }
        post(C1, FIRST + "/confirm-offer", "", 200);
        var items = get(RECRUITER, CHECKLIST, 200);
        assertEquals(4, items.size());
        for (var item : items) {
            assertEquals(1, item.path("application_id").asLong());
            assertFalse(item.path("item_name").asText().isBlank());
        }
    }

    @Test
    void noScoreCutoffAndNoChecklistLeakageAcrossApplications() throws Exception {
        propose(3, 201);
        propose(2, 201);
        for (int id : List.of(1, 2)) {
            post(C1, "/applications/" + id + "/accept", "", 200);
            post(C1, "/applications/" + id + "/confirm-offer", "", 200);
        }
        var first = call(RECRUITER, "PATCH", CHECKLIST, VISA, 200);
        assertEquals(List.of("виза", "жильё", "первичное обустройство", "разрешение на работу"),
                first.findValuesAsText("item_name"));
        assertTrue(first.get(0).get("completed").asBoolean());
        get(RECRUITER, "/applications/2/checklist", 200)
                .forEach(item -> assertFalse(item.get("completed").asBoolean()));
    }
}
