package bridge360.hiring;

import bridge360.Actor;
import bridge360.BusinessException;
import bridge360.Text;
import bridge360.db.Jdbc;
import bridge360.matching.CandidateMatcher;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

import static bridge360.Actor.Role.COMPANY;
import static bridge360.Actor.Role.RECRUITER;
import static bridge360.BusinessException.Kind.*;

record Catalog(Jdbc db, Actor actor) {
    record NewVacancy(String title, String specialization, Integer minExperienceYears, BigDecimal salaryBudgetMax) {}
    record NewCandidate(String name, String specialization, Integer experienceYears, BigDecimal salaryExpectation) {}

    record Vacancy(long vacancyId, long companyId, String title, String specialization,
                   int minExperienceYears, BigDecimal salaryBudgetMax, String status) {
        void requireOpen() {
            if (!status.equals("open")) {
                throw new BusinessException(CONFLICT, "Vacancy is closed");
            }
        }
    }

    record Candidate(long candidateId, String name, String specialization,
                     int experienceYears, BigDecimal salaryExpectation) {}

    Vacancy createVacancy(NewVacancy input) throws SQLException {
        actor.requireRole(COMPANY);
        validateYears(input.minExperienceYears(), "min_experience_years");
        validateSalary(input.salaryBudgetMax(), "salary_budget_max");
        long id = db.insert("""
                INSERT INTO vacancies (company_id, title, specialization, min_experience_years, salary_budget_max)
                VALUES (?, ?, ?, ?, ?)
                """, actor.companyId(), text(input.title(), "title"), text(input.specialization(), "specialization"),
                input.minExperienceYears(), input.salaryBudgetMax());
        return vacancy(id);
    }

    Candidate createCandidate(NewCandidate input) throws SQLException {
        actor.requireRole(RECRUITER);
        validateYears(input.experienceYears(), "experience_years");
        validateSalary(input.salaryExpectation(), "salary_expectation");
        long id = db.insert("""
                INSERT INTO candidates (name, specialization, experience_years, salary_expectation)
                VALUES (?, ?, ?, ?)
                """, text(input.name(), "name"), text(input.specialization(), "specialization"),
                input.experienceYears(), input.salaryExpectation());
        return candidate(id);
    }

    List<Vacancy> vacancies() throws SQLException {
        if (actor.role() == COMPANY) {
            return db.list("SELECT * FROM vacancies WHERE company_id = ? ORDER BY id",
                    Catalog::readVacancy, actor.companyId());
        }
        return db.list("SELECT * FROM vacancies ORDER BY id", Catalog::readVacancy);
    }

    Vacancy vacancy(long id) throws SQLException {
        return loadVacancy(id, false);
    }

    // All hiring mutations serialize on the same vacancy, including its manual closure.
    Vacancy lockOpenVacancy(long id) throws SQLException {
        Vacancy vacancy = loadVacancy(id, true);
        vacancy.requireOpen();
        return vacancy;
    }

    private Vacancy loadVacancy(long id, boolean lock) throws SQLException {
        Vacancy vacancy = db.first("SELECT * FROM vacancies WHERE id = ?" + (lock ? " FOR UPDATE" : ""),
                Catalog::readVacancy, id).orElseThrow(() -> new BusinessException(NOT_FOUND, "Vacancy not found"));
        actor.requireCompanyAccess(vacancy.companyId());
        return vacancy;
    }

    Candidate candidate(long id) throws SQLException {
        Candidate candidate = db.first("SELECT * FROM candidates WHERE id = ?", Catalog::readCandidate, id)
                .orElseThrow(() -> new BusinessException(NOT_FOUND, "Candidate not found"));
        if (actor.role() == COMPANY && db.first("""
                SELECT 1 FROM applications a JOIN vacancies v ON v.id = a.vacancy_id
                WHERE a.candidate_id = ? AND v.company_id = ?
                """, row -> true, id, actor.companyId()).isEmpty()) {
            throw new BusinessException(FORBIDDEN, "Candidate was not proposed to this company");
        }
        return candidate;
    }

    List<CandidateMatcher.Match> matches(long vacancyId, CandidateMatcher matcher) throws SQLException {
        actor.requireRole(RECRUITER);
        Vacancy vacancy = vacancy(vacancyId);
        vacancy.requireOpen();
        var requirements = new CandidateMatcher.Requirements(vacancy.specialization(),
                vacancy.minExperienceYears(), vacancy.salaryBudgetMax());
        var candidates = db.list("SELECT id, specialization, experience_years, salary_expectation FROM candidates",
                row -> new CandidateMatcher.Candidate(row.getLong("id"), row.getString("specialization"),
                        row.getInt("experience_years"), row.getBigDecimal("salary_expectation")));
        return matcher.match(requirements, candidates);
    }

    private static Vacancy readVacancy(ResultSet row) throws SQLException {
        return new Vacancy(row.getLong("id"), row.getLong("company_id"), row.getString("title"),
                row.getString("specialization"), row.getInt("min_experience_years"),
                row.getBigDecimal("salary_budget_max"), row.getString("status"));
    }

    static Candidate readCandidate(ResultSet row) throws SQLException {
        return new Candidate(row.getLong("id"), row.getString("name"), row.getString("specialization"),
                row.getInt("experience_years"), row.getBigDecimal("salary_expectation"));
    }

    static String text(String value, String field) {
        String normalized = value == null ? "" : Text.stripEdges(value);
        if (normalized.isEmpty()) {
            throw new BusinessException(INVALID, field + " is required");
        }
        return normalized;
    }

    private static void validateYears(Integer years, String field) {
        if (years == null) {
            throw new BusinessException(INVALID, field + " is required");
        }
        if (years < 0) {
            throw new BusinessException(INVALID, field + " must be non-negative");
        }
    }

    private static void validateSalary(BigDecimal amount, String field) {
        if (amount == null) {
            throw new BusinessException(INVALID, field + " is required");
        }
        if (amount.signum() <= 0) {
            throw new BusinessException(INVALID, field + " must be positive");
        }
        // Keep plain decimal explanations bounded even for exponential JSON input.
        if (amount.precision() > 1000 || Math.abs((long) amount.scale()) > 1000) {
            throw new BusinessException(INVALID, field + " exceeds the supported decimal range");
        }
    }
}
