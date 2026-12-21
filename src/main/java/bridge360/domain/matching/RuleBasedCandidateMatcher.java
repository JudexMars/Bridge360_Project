package bridge360.domain.matching;

import bridge360.domain.Candidate;
import bridge360.domain.Text;
import bridge360.domain.matching.Match.Criterion;

import java.util.Comparator;
import java.util.List;

public final class RuleBasedCandidateMatcher implements CandidateMatcher {
    @Override
    public List<Match> match(VacancyRequirements vacancy, List<Candidate> candidates) {
        return candidates.stream()
                .map(candidate -> evaluate(vacancy, candidate))
                .sorted(Comparator.comparingInt(Match::score).reversed()
                        .thenComparingLong(Match::candidateId))
                .toList();
    }

    private static Match evaluate(VacancyRequirements vacancy, Candidate candidate) {
        String actual = Text.stripEdges(candidate.specialization());
        String required = Text.stripEdges(vacancy.specialization());
        boolean specialization = actual.equalsIgnoreCase(required);
        boolean experience = candidate.experienceYears() >= vacancy.minExperienceYears();
        boolean salary = candidate.salaryExpectation().compareTo(vacancy.salaryBudgetMax()) <= 0;
        int score = (specialization ? 1 : 0) + (experience ? 1 : 0) + (salary ? 1 : 0);
        return new Match(candidate.candidateId(), candidate.name(), score,
                new Criterion(specialization, "%s. Специализация кандидата — %s, требуется %s."
                        .formatted(specialization ? "Специализация совпадает" : "Специализация различается",
                                actual, required)),
                new Criterion(experience, "%s. Опыт кандидата — %d, требуется не менее %d (в годах)."
                        .formatted(experience ? "Опыта достаточно" : "Опыта меньше требуемого",
                                candidate.experienceYears(), vacancy.minExperienceYears())),
                new Criterion(salary, "%s. Ожидания кандидата — %s, бюджет — до %s."
                        .formatted(salary ? "Ожидания укладываются в бюджет" : "Ожидания превышают бюджет",
                                candidate.salaryExpectation().toPlainString(),
                                vacancy.salaryBudgetMax().toPlainString())));
    }
}
