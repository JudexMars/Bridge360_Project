package bridge360.application;

import bridge360.application.port.AnalyticsRepository;
import bridge360.application.port.AnalyticsRepository.ApplicationRow;
import bridge360.application.port.AnalyticsRepository.Summary;
import bridge360.application.port.AnalyticsRepository.VacancyApplicationCount;
import bridge360.domain.Actor;

import java.util.List;

public final class AnalyticsService {
    private final Actor actor;
    private final VacancyService vacancies;
    private final AnalyticsRepository analytics;

    AnalyticsService(Actor actor, VacancyService vacancies, AnalyticsRepository analytics) {
        this.actor = actor;
        this.vacancies = vacancies;
        this.analytics = analytics;
    }

    public Summary summary() {
        return analytics.summary(actor);
    }

    public List<VacancyApplicationCount> countApplicationsByVacancy() {
        return analytics.countApplicationsByVacancy(actor);
    }

    public List<ApplicationRow> exportApplications(long vacancyId) {
        vacancies.getVacancy(vacancyId);
        return analytics.listApplicationRows(vacancyId);
    }
}
