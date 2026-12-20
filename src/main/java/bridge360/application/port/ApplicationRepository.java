package bridge360.application.port;

import bridge360.domain.Actor;
import bridge360.domain.ApplicationStatus;
import bridge360.domain.Candidate;
import bridge360.domain.JobApplication;
import bridge360.domain.StatusChange;

import java.util.List;

public interface ApplicationRepository {
    record ApplicationDetails(long applicationId, ApplicationStatus status, Candidate candidate) {}

    long create(long vacancyId, long candidateId);

    List<ApplicationDetails> listForVacancy(long vacancyId);

    long vacancyIdOf(long applicationId);

    JobApplication find(long applicationId);

    void updateStatus(long applicationId, ApplicationStatus status);

    boolean hasStartedCandidate(long vacancyId);

    void addHistory(long applicationId, ApplicationStatus from, ApplicationStatus to, Actor.Role role, String reason);

    List<StatusChange> history(long applicationId);
}
