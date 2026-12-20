package bridge360.application;

import bridge360.application.port.ApplicationRepository;
import bridge360.application.port.ApplicationRepository.ApplicationDetails;
import bridge360.domain.Actor;
import bridge360.domain.BusinessException;
import bridge360.domain.HiringAction;
import bridge360.domain.JobApplication;
import bridge360.domain.StatusChange;
import bridge360.domain.Vacancy;

import java.util.List;

import static bridge360.domain.Actor.Role.RECRUITER;
import static bridge360.domain.ApplicationStatus.PROPOSED;
import static bridge360.domain.BusinessException.Kind.CONFLICT;
import static bridge360.domain.BusinessException.Kind.INVALID;

public final class HiringService {
    private final Actor actor;
    private final VacancyService vacancies;
    private final CandidateService candidates;
    private final ApplicationRepository applications;
    private final RelocationService relocation;

    HiringService(Actor actor, VacancyService vacancies, CandidateService candidates,
                  ApplicationRepository applications, RelocationService relocation) {
        this.actor = actor;
        this.vacancies = vacancies;
        this.candidates = candidates;
        this.applications = applications;
        this.relocation = relocation;
    }

    public JobApplication proposeCandidate(long vacancyId, Long candidateId) {
        actor.requireRole(RECRUITER);
        if (candidateId == null) {
            throw new BusinessException(INVALID, "candidate_id is required");
        }
        if (candidateId <= 0) {
            throw new BusinessException(INVALID, "Expected a positive candidate_id");
        }
        vacancies.lockAndCheckOpenVacancy(vacancyId);
        candidates.getCandidate(candidateId);
        long applicationId = applications.create(vacancyId, candidateId);
        applications.addHistory(applicationId, null, PROPOSED, actor.role(), null);
        return new JobApplication(applicationId, vacancyId, candidateId, PROPOSED);
    }

    public List<ApplicationDetails> listApplications(long vacancyId) {
        vacancies.getVacancy(vacancyId);
        return applications.listForVacancy(vacancyId);
    }

    public JobApplication changeStatus(long applicationId, HiringAction action, String reason) {
        action.checkRole(actor);
        // Only the parent ID is immutable. Read the status after acquiring the common vacancy lock.
        vacancies.lockAndCheckOpenVacancy(applications.vacancyIdOf(applicationId));
        JobApplication current = applications.find(applicationId);
        var change = action.apply(current.status(), reason);
        applications.updateStatus(applicationId, change.status());
        applications.addHistory(applicationId, current.status(), change.status(), actor.role(), change.reason());
        if (action == HiringAction.CONFIRM_OFFER) {
            relocation.createChecklist(applicationId);
        }
        return current.withStatus(change.status());
    }

    public Vacancy closeVacancy(long vacancyId) {
        actor.requireRole(RECRUITER);
        vacancies.lockAndCheckOpenVacancy(vacancyId);
        if (!applications.hasStartedCandidate(vacancyId)) {
            throw new BusinessException(CONFLICT, "No candidate has started work");
        }
        vacancies.close(vacancyId);
        return vacancies.getVacancy(vacancyId);
    }

    public List<StatusChange> getStatusHistory(long applicationId) {
        vacancies.getVacancy(applications.vacancyIdOf(applicationId));
        return applications.history(applicationId);
    }
}
