package bridge360;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TransitionMatrixTest extends ApiTest {
    private static final String APPLICATION = "/applications/1";
    private static final String LIST = "/vacancies/1/applications";
    private static final String REASON = "{\"reason\":\"Опыт\"}";

    private record Action(String path, int actor, String from, String body) {}

    // Independent of the production transition table so a change of permissions breaks this test.
    private static final List<Action> ACTIONS = List.of(
            new Action("/accept", C1, "proposed", ""),
            new Action("/reject", C1, "proposed", REASON),
            new Action("/confirm-offer", C1, "accepted", ""),
            new Action("/start", RECRUITER, "offer_confirmed", ""));

    @ParameterizedTest
    @ValueSource(strings = {"proposed", "accepted", "offer_confirmed", "started", "rejected"})
    void everyForbiddenActionPreservesTheFullState(String status) throws Exception {
        seed();
        prepare(status);
        assertEquals(status, get(C1, LIST, 200).at("/0/status").asText());
        var before = snapshot(status);
        for (var action : ACTIONS) {
            for (int actor : List.of(C1, C2, RECRUITER)) {
                boolean wrongActor = actor != action.actor();
                if (wrongActor || !status.equals(action.from())) {
                    post(actor, APPLICATION + action.path(), action.body(), wrongActor ? 403 : 409);
                    assertEquals(before, snapshot(status), status + " " + action.path() + " actor=" + actor);
                }
            }
        }
    }

    private void prepare(String status) throws Exception {
        post(RECRUITER, LIST, "{\"candidate_id\":1}", 201);
        if ("rejected".equals(status)) {
            post(C1, APPLICATION + "/reject", REASON, 200);
            return;
        }
        if (!"proposed".equals(status)) {
            post(C1, APPLICATION + "/accept", "", 200);
        }
        if (hasChecklist(status)) {
            post(C1, APPLICATION + "/confirm-offer", "", 200);
        }
        if ("started".equals(status)) {
            post(RECRUITER, APPLICATION + "/start", "", 200);
        }
    }

    private static boolean hasChecklist(String status) {
        return "started".equals(status) || "offer_confirmed".equals(status);
    }

    private List<JsonNode> snapshot(String status) throws Exception {
        return List.of(get(RECRUITER, "/vacancies/1", 200), get(C1, LIST, 200),
                get(C1, APPLICATION + "/history", 200),
                get(RECRUITER, APPLICATION + "/checklist", hasChecklist(status) ? 200 : 404),
                get(RECRUITER, "/analytics", 200));
    }
}
