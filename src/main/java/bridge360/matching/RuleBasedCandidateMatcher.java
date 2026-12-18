package bridge360.matching;

import java.util.Comparator;
import java.util.List;

public final class RuleBasedCandidateMatcher implements CandidateMatcher {
    @Override
    public List<Match> match(Requirements vacancy, List<Candidate> candidates) {
        return candidates.stream()
                .map(candidate -> evaluate(vacancy, candidate))
                .sorted(Comparator.comparingInt(Match::score).reversed()
                        .thenComparingLong(Match::candidateId))
                .toList();
    }

    private Match evaluate(Requirements vacancy, Candidate candidate) {
        boolean specialization = candidate.specialization().strip()
                .equalsIgnoreCase(vacancy.specialization().strip());
        boolean experience = candidate.experienceYears() >= vacancy.minExperienceYears();
        boolean salary = candidate.salaryExpectation().compareTo(vacancy.salaryBudgetMax()) <= 0;
        int score = (specialization ? 1 : 0) + (experience ? 1 : 0) + (salary ? 1 : 0);
        return new Match(candidate.id(), score,
                new Criterion(specialization, "%s. Специализация кандидата — %s, требуется %s."
                        .formatted(specialization ? "Специализация совпадает" : "Специализация различается",
                                candidate.specialization().strip(), vacancy.specialization().strip())),
                new Criterion(experience, "%s. Опыт кандидата — %d, требуется не менее %d (в годах)."
                        .formatted(experience ? "Опыта достаточно" : "Опыта меньше требуемого",
                                candidate.experienceYears(), vacancy.minExperienceYears())),
                new Criterion(salary, "%s. Ожидания кандидата — %s, бюджет — до %s."
                        .formatted(salary ? "Ожидания укладываются в бюджет" : "Ожидания превышают бюджет",
                                candidate.salaryExpectation().toPlainString(),
                                vacancy.salaryBudgetMax().toPlainString())));
    }
}
