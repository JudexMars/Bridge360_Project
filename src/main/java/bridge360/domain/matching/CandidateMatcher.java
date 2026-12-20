package bridge360.domain.matching;

import java.math.BigDecimal;
import java.util.List;

@FunctionalInterface
public interface CandidateMatcher {
    /** All candidates ordered by descending score, then ascending candidate ID. */
    List<Match> match(Requirements vacancy, List<Candidate> candidates);

    record Requirements(String specialization, int minExperienceYears, BigDecimal salaryBudgetMax) {}

    record Candidate(long id, String specialization, int experienceYears, BigDecimal salaryExpectation) {}

    record Criterion(boolean met, String explanation) {}

    record Match(long candidateId, int score, Criterion specialization, Criterion experience, Criterion salary) {}
}
