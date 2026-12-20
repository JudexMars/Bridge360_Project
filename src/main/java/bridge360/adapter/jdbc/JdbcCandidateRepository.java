package bridge360.adapter.jdbc;

import bridge360.application.port.CandidateRepository;
import bridge360.domain.BusinessException;
import bridge360.domain.Candidate;
import bridge360.domain.matching.CandidateMatcher;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

record JdbcCandidateRepository(Jdbc db) implements CandidateRepository {
    @Override
    public Candidate create(String name, String specialization, int experienceYears, BigDecimal salaryExpectation) {
        long id = db.insert("""
                INSERT INTO candidates (name, specialization, experience_years, salary_expectation)
                VALUES (?, ?, ?, ?)
                """, name, specialization, experienceYears, salaryExpectation);
        return find(id);
    }

    @Override
    public Candidate find(long candidateId) {
        return db.first("SELECT * FROM candidates WHERE id = ?", JdbcCandidateRepository::readCandidate, candidateId)
                .orElseThrow(() -> new BusinessException(BusinessException.Kind.NOT_FOUND, "Candidate not found"));
    }

    @Override
    public boolean wasProposedTo(long candidateId, long companyId) {
        return db.first("""
                SELECT 1 FROM applications a JOIN vacancies v ON v.id = a.vacancy_id
                WHERE a.candidate_id = ? AND v.company_id = ?
                """, row -> true, candidateId, companyId).isPresent();
    }

    @Override
    public List<CandidateMatcher.Candidate> listForMatching() {
        return db.list("SELECT id, specialization, experience_years, salary_expectation FROM candidates",
                row -> new CandidateMatcher.Candidate(row.getLong("id"), row.getString("specialization"),
                        row.getInt("experience_years"), row.getBigDecimal("salary_expectation")));
    }

    static Candidate readCandidate(ResultSet row) throws SQLException {
        return new Candidate(row.getLong("id"), row.getString("name"), row.getString("specialization"),
                row.getInt("experience_years"), row.getBigDecimal("salary_expectation"));
    }
}
