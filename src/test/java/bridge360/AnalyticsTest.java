package bridge360;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AnalyticsTest extends ApiTest {
    @Test
    void countsOnlyVisibleCurrentStatesAndSurvivesRestart() throws Exception {
        var empty = get(RECRUITER, "/analytics", 200);
        assertEquals(2, empty.get("vacancies").size());
        assertEquals(5, empty.get("applications").size());
        empty.get("applications").forEach(count -> assertEquals(0, count.asInt()));
        seed();
        post(RECRUITER, "/vacancies/1/applications", "{\"candidate_id\":1}", 201);
        post(RECRUITER, "/vacancies/1/applications", "{\"candidate_id\":2}", 201);
        post(C1, "/applications/1/accept", "", 200);
        assertEquals(1, count(C1, "accepted"));
        post(C1, "/applications/1/confirm-offer", "", 200);
        assertEquals(1, count(C1, "offer_confirmed"));
        post(RECRUITER, "/applications/1/start", "", 200);
        post(RECRUITER, "/vacancies/1/close", "", 200);
        post(RECRUITER, "/vacancies/2/applications", "{\"candidate_id\":1}", 201);
        post(C2, "/applications/3/reject", "{\"reason\":\"budget\"}", 200);
        var all = get(RECRUITER, "/analytics", 200);
        assertEquals(1, all.at("/vacancies/open").asInt());
        assertEquals(1, all.at("/vacancies/closed").asInt());
        assertEquals(1, all.at("/applications/started").asInt());
        assertEquals(1, all.at("/applications/proposed").asInt());
        assertEquals(1, all.at("/applications/rejected").asInt());
        assertEquals(0, all.at("/applications/accepted").asInt());
        assertEquals(0, all.at("/applications/offer_confirmed").asInt());
        assertEquals(1, count(C1, "started"));
        assertEquals(1, count(C2, "rejected"));
        assertEquals(0, count(C1, "rejected"));
        assertEquals(0, count(C2, "started"));
        assertEquals(0, get(C2, "/analytics", 200).at("/vacancies/closed").asInt());
        stop();
        start();
        assertEquals(all, get(RECRUITER, "/analytics", 200));
    }

    private int count(int actor, String status) throws Exception {
        return get(actor, "/analytics", 200).get("applications").get(status).asInt();
    }

    @Test
    void breakdownIncludesEmptyVacanciesAndCsvRespectsOwnership() throws Exception {
        seed();
        post(RECRUITER, "/vacancies/1/applications", "{\"candidate_id\":3}", 201);
        post(C1, "/applications/1/accept", "{}", 200);
        post(RECRUITER, "/vacancies/1/applications", "{\"candidate_id\":1}", 201);
        var rows = get(RECRUITER, "/analytics/vacancies", 200);
        assertEquals(2, rows.size());
        assertEquals(2, rows.get(0).get("applications").asInt());
        assertEquals(0, rows.get(1).get("applications").asInt());
        assertEquals(1, get(C2, "/analytics/vacancies", 200).size());
        assertEquals(2, get(C2, "/analytics/vacancies", 200).get(0).get("vacancy_id").asLong());
        String path = "/vacancies/1/applications.csv";
        get(C2, path, 403);
        var csv = send(C1, "GET", path, "");
        assertEquals(200, csv.statusCode());
        assertTrue(csv.headers().firstValue("Content-Type").orElseThrow().startsWith("text/csv"));
        assertTrue(csv.headers().firstValue("Content-Disposition").orElseThrow().contains("attachment"));
        assertEquals("application_id,candidate_id,status\r\n1,3,accepted\r\n2,1,proposed\r\n", csv.body());
        assertEquals(csv.body(), send(RECRUITER, "GET", path, "").body());
    }
}
