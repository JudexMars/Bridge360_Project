package bridge360.application.port;

import bridge360.domain.Actor;
import bridge360.domain.Vacancy;

import java.math.BigDecimal;
import java.util.List;

public interface VacancyRepository {
    boolean companyExists(long companyId);

    Vacancy create(long companyId, String title, String specialization, int minExperienceYears,
                   BigDecimal salaryBudgetMax);

    List<Vacancy> listVisibleTo(Actor actor);

    Vacancy find(long vacancyId);

    /** Serialize all hiring decisions for a vacancy until the transaction ends. */
    Vacancy lockForUpdate(long vacancyId);

    void close(long vacancyId);
}
