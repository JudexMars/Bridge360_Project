package bridge360.adapter.jdbc;

import bridge360.application.port.VacancyRepository;
import bridge360.domain.Actor;
import bridge360.domain.BusinessException;
import bridge360.domain.Vacancy;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;

record JdbcVacancyRepository(Jdbc db) implements VacancyRepository {
    @Override
    public boolean companyExists(long companyId) {
        return db.first("SELECT 1 FROM companies WHERE id = ?", row -> true, companyId).isPresent();
    }

    @Override
    public Vacancy create(long companyId, String title, String specialization, int minExperienceYears,
                          BigDecimal salaryBudgetMax) {
        long id = db.insert("""
                INSERT INTO vacancies (company_id, title, specialization, min_experience_years, salary_budget_max)
                VALUES (?, ?, ?, ?, ?)
                """, companyId, title, specialization, minExperienceYears, salaryBudgetMax);
        return find(id);
    }

    @Override
    public List<Vacancy> listVisibleTo(Actor actor) {
        if (actor.role() == Actor.Role.COMPANY) {
            return db.list("SELECT * FROM vacancies WHERE company_id = ? ORDER BY id",
                    JdbcVacancyRepository::readVacancy, actor.companyId());
        }
        return db.list("SELECT * FROM vacancies ORDER BY id", JdbcVacancyRepository::readVacancy);
    }

    @Override
    public Vacancy find(long vacancyId) {
        return load(vacancyId, false);
    }

    @Override
    public Vacancy lockForUpdate(long vacancyId) {
        return load(vacancyId, true);
    }

    private Vacancy load(long vacancyId, boolean lock) {
        String sql = "SELECT * FROM vacancies WHERE id = ?" + (lock ? " FOR UPDATE" : "");
        return db.first(sql, JdbcVacancyRepository::readVacancy, vacancyId)
                .orElseThrow(() -> new BusinessException(BusinessException.Kind.NOT_FOUND, "Vacancy not found"));
    }

    @Override
    public void close(long vacancyId) {
        db.update("UPDATE vacancies SET status = 'closed' WHERE id = ?", vacancyId);
    }

    private static Vacancy readVacancy(ResultSet row) throws SQLException {
        return new Vacancy(row.getLong("id"), row.getLong("company_id"), row.getString("title"),
                row.getString("specialization"), row.getInt("min_experience_years"),
                row.getBigDecimal("salary_budget_max"),
                Vacancy.Status.valueOf(row.getString("status").toUpperCase(Locale.ROOT)));
    }
}
