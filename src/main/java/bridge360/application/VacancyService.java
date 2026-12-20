package bridge360.application;

import bridge360.application.port.VacancyRepository;
import bridge360.domain.Actor;
import bridge360.domain.Vacancy;

import java.math.BigDecimal;
import java.util.List;

import static bridge360.domain.Actor.Role.COMPANY;
import static bridge360.domain.Validation.*;

public final class VacancyService {
    public record NewVacancy(String title, String specialization, Integer minExperienceYears,
                             BigDecimal salaryBudgetMax) {}

    private final Actor actor;
    private final VacancyRepository vacancies;

    VacancyService(Actor actor, VacancyRepository vacancies) {
        this.actor = actor;
        this.vacancies = vacancies;
    }

    public Vacancy createVacancy(NewVacancy input) {
        actor.requireRole(COMPANY);
        validateYears(input.minExperienceYears(), "min_experience_years");
        validateSalary(input.salaryBudgetMax(), "salary_budget_max");
        return vacancies.create(actor.companyId(), requireText(input.title(), "title"),
                requireText(input.specialization(), "specialization"),
                input.minExperienceYears(), input.salaryBudgetMax());
    }

    public List<Vacancy> listVacancies() {
        return vacancies.listVisibleTo(actor);
    }

    public Vacancy getVacancy(long vacancyId) {
        Vacancy vacancy = vacancies.find(vacancyId);
        actor.requireCompanyAccess(vacancy.companyId());
        return vacancy;
    }

    void lockAndCheckOpenVacancy(long vacancyId) {
        Vacancy vacancy = vacancies.lockForUpdate(vacancyId);
        actor.requireCompanyAccess(vacancy.companyId());
        vacancy.requireOpen();
    }

    void close(long vacancyId) {
        vacancies.close(vacancyId);
    }
}
