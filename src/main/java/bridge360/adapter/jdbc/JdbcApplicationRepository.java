package bridge360.adapter.jdbc;

import bridge360.application.port.ApplicationRepository;
import bridge360.application.port.StorageException;
import bridge360.application.view.ApplicationDetails;
import bridge360.domain.Actor;
import bridge360.domain.ApplicationStatus;
import bridge360.domain.BusinessException;
import bridge360.domain.JobApplication;
import bridge360.domain.StatusChange;

import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;

import static bridge360.domain.BusinessException.Kind.CONFLICT;
import static bridge360.domain.BusinessException.Kind.NOT_FOUND;

record JdbcApplicationRepository(Jdbc db) implements ApplicationRepository {
    @Override
    public long create(long vacancyId, long candidateId) {
        try {
            return db.insert("INSERT INTO applications (vacancy_id, candidate_id) VALUES (?, ?)",
                    vacancyId, candidateId);
        } catch (StorageException failure) {
            if (failure.getCause() instanceof SQLException sql && "23505".equals(sql.getSQLState())) {
                throw new BusinessException(CONFLICT, "Record already exists");
            }
            throw failure;
        }
    }

    @Override
    public List<ApplicationDetails> listForVacancy(long vacancyId) {
        return db.list("""
                SELECT a.id AS application_id, a.status, c.*
                FROM applications a JOIN candidates c ON c.id = a.candidate_id
                WHERE a.vacancy_id = ? ORDER BY a.id
                """, row -> new ApplicationDetails(row.getLong("application_id"), readStatus(row.getString("status")),
                JdbcCandidateRepository.readCandidate(row)), vacancyId);
    }

    @Override
    public long vacancyIdOf(long applicationId) {
        return db.first("SELECT vacancy_id FROM applications WHERE id = ?", row -> row.getLong(1), applicationId)
                .orElseThrow(() -> new BusinessException(NOT_FOUND, "Application not found"));
    }

    @Override
    public JobApplication find(long applicationId) {
        return db.first("SELECT * FROM applications WHERE id = ?", row -> new JobApplication(
                row.getLong("id"), row.getLong("vacancy_id"), row.getLong("candidate_id"),
                readStatus(row.getString("status"))), applicationId)
                .orElseThrow(() -> new BusinessException(NOT_FOUND, "Application not found"));
    }

    @Override
    public void updateStatus(long applicationId, ApplicationStatus status) {
        db.update("UPDATE applications SET status = ? WHERE id = ?", storedStatus(status), applicationId);
    }

    @Override
    public boolean hasStartedCandidate(long vacancyId) {
        return db.first("SELECT 1 FROM applications WHERE vacancy_id = ? AND status = 'started'",
                row -> true, vacancyId).isPresent();
    }

    @Override
    public void addHistory(long applicationId, ApplicationStatus from, ApplicationStatus to,
                           Actor.Role role, String reason) {
        db.update("""
                INSERT INTO application_history (application_id, from_status, to_status, actor_role, reason)
                VALUES (?, ?, ?, ?, ?)
                """, applicationId, storedStatus(from), storedStatus(to), role.name().toLowerCase(Locale.ROOT), reason);
    }

    @Override
    public List<StatusChange> history(long applicationId) {
        return db.list("""
                SELECT changed_at, from_status, to_status, actor_role, reason
                FROM application_history WHERE application_id = ? ORDER BY id
                """, row -> {
                    // Only the first history entry has no previous status.
                    String previous = row.getString("from_status");
                    return new StatusChange(row.getObject("changed_at", OffsetDateTime.class).toString(),
                            previous == null ? null : readStatus(previous), readStatus(row.getString("to_status")),
                            Actor.Role.valueOf(row.getString("actor_role").toUpperCase(Locale.ROOT)),
                            row.getString("reason"));
                }, applicationId);
    }

    static ApplicationStatus readStatus(String value) {
        return ApplicationStatus.valueOf(value.toUpperCase(Locale.ROOT));
    }

    private static String storedStatus(ApplicationStatus status) {
        return status == null ? null : status.name().toLowerCase(Locale.ROOT);
    }
}
