package bridge360;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CardsTest extends ApiTest {
    @Test
    void nonBreakingSpacesCannotStandInForCardFields() throws Exception {
        post(C1, "/vacancies", V1.replace("Java-разработчик", "\u00a0"), 400);
        post(C1, "/vacancies", V1.replace(" Java ", "\u202f"), 400);
        post(RECRUITER, "/candidates", K1.replace("Иван", " \u00a0\u202f"), 400);
        post(RECRUITER, "/candidates", K1.replace("java", "\u2007"), 400);
        assertTrue(get(C1, "/vacancies", 200).isEmpty());
        post(C1, "/vacancies", V1, 201);
        assertTrue(get(RECRUITER, "/vacancies/1/matches", 200).isEmpty());
    }

    @Test
    void cardsTrimUnicodeEdgesButKeepInternalSpaces() throws Exception {
        post(C1, "/vacancies", V1.replace(" Java ", "\u202f Java\u00a0"), 201);
        post(RECRUITER, "/candidates", K1.replace("java", "\u00a0jAvA\u202f")
                .replace("Иван", "\u00a0Иван  Петров\u202f"), 201);
        var card = get(RECRUITER, "/candidates/1", 200);
        assertEquals("Иван  Петров", card.path("name").asText());
        assertEquals("jAvA", card.path("specialization").asText());
        assertEquals("Java", get(C1, "/vacancies/1", 200).path("specialization").asText());
        assertEquals(3, get(RECRUITER, "/vacancies/1/matches", 200).at("/0/score").asInt());
    }

    @Test
    void cardsAreVisibleOnlyToTheirAudience() throws Exception {
        seed();
        var vacancy = get(C1, "/vacancies/1", 200);
        assertEquals("open", vacancy.get("status").asText());
        assertEquals(1, vacancy.get("company_id").asLong());
        assertEquals(vacancy, get(RECRUITER, "/vacancies/1", 200));
        assertEquals(2, get(RECRUITER, "/vacancies", 200).size());
        var own = get(C2, "/vacancies", 200);
        assertEquals(1, own.size());
        assertEquals(2, own.get(0).get("vacancy_id").asLong());
        get(C2, "/vacancies/1", 403);
        get(RECRUITER, "/vacancies/99", 404);
        get(C1, "/candidates/1", 403);
        assertEquals("Иван", get(RECRUITER, "/candidates/1", 200).get("name").asText());
        post(RECRUITER, "/vacancies", V1, 403);
        post(C1, "/candidates", K1, 403);
        get(C1, "/vacancies/1/matches", 403);
    }

    @Test
    void invalidCardsDoNotPersist() throws Exception {
        for (String invalid : List.of("{}", V1.replace("Java-разработчик", "   "),
                V1.replace(" Java ", ""), V1.replace(":3,", ":-1,"), V1.replace("200000", "0"),
                V1.replace("200000", "0.001"), V1.replace("200000", "1e25"),
                V1.replace("{", "{\"company_id\":2,"))) {
            post(C1, "/vacancies", invalid, 400);
        }
        assertTrue(get(C1, "/vacancies", 200).isEmpty());
        for (String invalid : List.of("{}", K1.replace("Иван", " "), K1.replace("\"java\"", "null"),
                K1.replace("\"Иван\"", "123"), K1.replace(":4,", ":1.5,"),
                K1.replace("180000", "-1"), K1.replace("\"experience_years\":4,", ""))) {
            post(RECRUITER, "/candidates", invalid, 400);
        }
        post(C1, "/vacancies", V1.replace(":3,", ":0,"), 201);
        assertTrue(get(RECRUITER, "/vacancies/1/matches", 200).isEmpty());
    }

    @Test
    void bothVacanciesMatchTheAssignmentExamples() throws Exception {
        seed();
        var java = get(RECRUITER, "/vacancies/1/matches", 200);
        assertEquals(List.of(1, 2, 3), java.findValues("candidate_id").stream().map(n -> n.asInt()).toList());
        assertEquals(List.of(3, 2, 0), java.findValues("score").stream().map(n -> n.asInt()).toList());
        var qa = get(RECRUITER, "/vacancies/2/matches", 200);
        assertEquals(List.of(1, 3, 2), qa.findValues("candidate_id").stream().map(n -> n.asInt()).toList());
        assertEquals(List.of(1, 1, 0), qa.findValues("score").stream().map(n -> n.asInt()).toList());
        for (var match : qa) {
            for (String key : List.of("specialization", "experience", "salary")) {
                assertTrue(match.get(key).get("met").isBoolean());
                assertFalse(match.get(key).get("explanation").asText().isBlank());
            }
        }
    }
}
