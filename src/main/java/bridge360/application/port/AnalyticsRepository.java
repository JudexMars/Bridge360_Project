package bridge360.application.port;

import bridge360.application.view.ApplicationRow;
import bridge360.application.view.HiringSummary;
import bridge360.application.view.VacancyApplicationCount;
import bridge360.domain.Actor;

import java.util.List;

public interface AnalyticsRepository {
    HiringSummary summary(Actor actor);

    List<VacancyApplicationCount> countApplicationsByVacancy(Actor actor);

    List<ApplicationRow> listApplicationRows(long vacancyId);
}
