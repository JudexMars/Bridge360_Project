package bridge360.domain.matching;

import bridge360.domain.matching.CandidateMatcher.Candidate;
import bridge360.domain.matching.CandidateMatcher.Match;
import bridge360.domain.matching.CandidateMatcher.Requirements;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RuleBasedCandidateMatcherTest {
    @Test
    void unicodeEdgesInExistingRecordsDoNotChangeScoreOrExplanation() {
        var match = new RuleBasedCandidateMatcher().match(
                new Requirements("\u00a0Java ", 0, BigDecimal.TEN),
                List.of(new Candidate(1, "JAVA\u202f", 0, BigDecimal.TEN))).get(0);
        assertEquals(3, match.score());
        assertTrue(match.specialization().explanation().contains("JAVA, требуется Java."));
    }

    @Test
    void scoresAllCriteriaAndOrdersTiesById() {
        var matches = new RuleBasedCandidateMatcher().match(
                new Requirements(" Java ", 3, new BigDecimal("200000")),
                List.of(new Candidate(3, "QA", 1, new BigDecimal("230000")),
                        new Candidate(4, "java", 1, new BigDecimal("230000")),
                        new Candidate(2, "QA", 3, new BigDecimal("230000")),
                        new Candidate(1, "jAvA", 3, new BigDecimal("200000.00"))));

        assertEquals(List.of(1L, 2L, 4L, 3L), matches.stream().map(Match::candidateId).toList());
        assertEquals(List.of(3, 1, 1, 0), matches.stream().map(Match::score).toList());
        assertTrue(matches.get(0).specialization().met());
        assertTrue(matches.get(1).experience().met());
        assertFalse(matches.get(1).salary().met());
        assertTrue(matches.get(3).specialization().explanation().contains("QA, требуется Java"));
        assertTrue(matches.get(3).experience().explanation().contains("1, требуется не менее 3"));
        assertTrue(matches.get(3).salary().explanation().contains("230000, бюджет — до 200000"));
    }
}
