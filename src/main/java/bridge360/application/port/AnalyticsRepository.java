package bridge360.application.port;

import bridge360.domain.Actor;
import bridge360.domain.ApplicationStatus;

import java.util.List;

public interface AnalyticsRepository {
    record VacancyCounts(long open, long closed) {}
    record ApplicationCounts(long proposed, long accepted, long rejected, long offerConfirmed, long started) {}
    record Summary(VacancyCounts vacancies, ApplicationCounts applications) {}
    record VacancyApplicationCount(long vacancyId, long applications) {}
    record ApplicationRow(long applicationId, long candidateId, ApplicationStatus status) {}

    Summary summary(Actor actor);

    List<VacancyApplicationCount> countApplicationsByVacancy(Actor actor);

    List<ApplicationRow> listApplicationRows(long vacancyId);
}
