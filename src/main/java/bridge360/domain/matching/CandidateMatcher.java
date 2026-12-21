package bridge360.domain.matching;

import bridge360.domain.Candidate;

import java.util.List;

@FunctionalInterface
public interface CandidateMatcher {
    /** All candidates ordered by descending score, then ascending candidate ID. */
    List<Match> match(VacancyRequirements vacancy, List<Candidate> candidates);
}
