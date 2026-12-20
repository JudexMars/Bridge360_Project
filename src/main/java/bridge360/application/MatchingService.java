package bridge360.application;

import bridge360.application.port.CandidateRepository;
import bridge360.domain.Actor;
import bridge360.domain.matching.CandidateMatcher;
import bridge360.domain.matching.Match;
import bridge360.domain.matching.VacancyRequirements;

import java.util.List;

public final class MatchingService {
    private final Actor actor;
    private final VacancyService vacancies;
    private final CandidateRepository candidates;
    private final CandidateMatcher matcher;

    MatchingService(Actor actor, VacancyService vacancies, CandidateRepository candidates, CandidateMatcher matcher) {
        this.actor = actor;
        this.vacancies = vacancies;
        this.candidates = candidates;
        this.matcher = matcher;
    }

    public List<Match> findMatchingCandidates(long vacancyId) {
        actor.requireRole(Actor.Role.RECRUITER);
        var vacancy = vacancies.getVacancy(vacancyId);
        vacancy.requireOpen();
        var requirements = new VacancyRequirements(vacancy.specialization(),
                vacancy.minExperienceYears(), vacancy.salaryBudgetMax());
        return matcher.match(requirements, candidates.listForMatching());
    }
}
