package bridge360.application;

import bridge360.application.port.CandidateRepository;
import bridge360.domain.Actor;
import bridge360.domain.BusinessException;
import bridge360.domain.Candidate;

import java.math.BigDecimal;

import static bridge360.domain.Actor.Role.COMPANY;
import static bridge360.domain.Actor.Role.RECRUITER;
import static bridge360.domain.Validation.*;

public final class CandidateService {
    public record NewCandidate(String name, String specialization, Integer experienceYears,
                               BigDecimal salaryExpectation) {}

    private final Actor actor;
    private final CandidateRepository candidates;

    CandidateService(Actor actor, CandidateRepository candidates) {
        this.actor = actor;
        this.candidates = candidates;
    }

    public Candidate createCandidate(NewCandidate input) {
        actor.requireRole(RECRUITER);
        validateYears(input.experienceYears(), "experience_years");
        validateSalary(input.salaryExpectation(), "salary_expectation");
        return candidates.create(requireText(input.name(), "name"),
                requireText(input.specialization(), "specialization"),
                input.experienceYears(), input.salaryExpectation());
    }

    public Candidate getCandidate(long candidateId) {
        Candidate candidate = candidates.find(candidateId);
        if (actor.role() == COMPANY && !candidates.wasProposedTo(candidateId, actor.companyId())) {
            throw new BusinessException(BusinessException.Kind.FORBIDDEN, "Candidate was not proposed to this company");
        }
        return candidate;
    }
}
