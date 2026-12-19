package bridge360.hiring;

import bridge360.Actor;
import bridge360.BusinessException;
import bridge360.db.Jdbc;
import bridge360.relocation.JdbcChecklist;

import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;

import static bridge360.Actor.Role.COMPANY;
import static bridge360.Actor.Role.RECRUITER;
import static bridge360.BusinessException.Kind.*;

final class Applications {
    enum Action {
        ACCEPT(COMPANY, "proposed", "accepted"),
        REJECT(COMPANY, "proposed", "rejected"),
        CONFIRM(COMPANY, "accepted", "offer_confirmed"),
        START(RECRUITER, "offer_confirmed", "started");

        final Actor.Role role;
        final String from;
        final String to;

        Action(Actor.Role role, String from, String to) {
            this.role = role;
            this.from = from;
            this.to = to;
        }
    }

    record Proposal(Long candidateId) {}
    record Rejection(String reason) {}
    record ChecklistItem(long applicationId, String itemName, boolean completed) {}
    record Completion(String itemName) {}
    record Application(long applicationId, long vacancyId, long candidateId, String status) {}
    record Offer(long applicationId, String status, Catalog.Candidate candidate) {}
    record Event(String changedAt, String fromStatus, String toStatus, String actorRole, String reason) {}

    private final Catalog catalog;
    private final Actor actor;
    private final Jdbc db;
    private final JdbcChecklist checklist;

    Applications(Catalog catalog, JdbcChecklist checklist) {
        this.catalog = catalog;
        this.actor = catalog.actor();
        this.db = catalog.db();
        this.checklist = checklist;
    }

    Application propose(long vacancyId, Long candidateId) throws SQLException {
        actor.requireRole(RECRUITER);
        if (candidateId == null) {
            throw new BusinessException(INVALID, "candidate_id is required");
        }
        if (candidateId <= 0) {
            throw new BusinessException(INVALID, "Expected a positive candidate_id");
        }
        catalog.lockOpenVacancy(vacancyId);
        catalog.candidate(candidateId);
        long id = db.insert("INSERT INTO applications (vacancy_id, candidate_id) VALUES (?, ?)",
                vacancyId, candidateId);
        recordEvent(id, null, "proposed", null);
        return new Application(id, vacancyId, candidateId, "proposed");
    }

    List<Offer> offers(long vacancyId) throws SQLException {
        catalog.vacancy(vacancyId);
        return db.list("""
                SELECT a.id AS application_id, a.status, c.*
                FROM applications a JOIN candidates c ON c.id = a.candidate_id
                WHERE a.vacancy_id = ? ORDER BY a.id
                """, row -> new Offer(row.getLong("application_id"), row.getString("status"),
                Catalog.readCandidate(row)), vacancyId);
    }

    Application transition(long id, Action action, String reason) throws SQLException {
        actor.requireRole(action.role);
        // The parent ID is immutable. Read the current status only after locking the vacancy.
        long vacancyId = vacancyId(id);
        catalog.lockOpenVacancy(vacancyId);
        Application current = application(id);
        if (!action.from.equals(current.status())) {
            throw new BusinessException(CONFLICT, "Cannot change status from " + current.status() + " to " + action.to);
        }
        String rejection = action == Action.REJECT ? Catalog.text(reason, "reason") : null;
        db.update("UPDATE applications SET status = ? WHERE id = ?", action.to, id);
        recordEvent(id, current.status(), action.to, rejection);
        if (action == Action.CONFIRM) {
            checklist.createChecklist(db.connection(), id);
        }
        return new Application(id, vacancyId, current.candidateId(), action.to);
    }

    Catalog.Vacancy close(long id) throws SQLException {
        actor.requireRole(RECRUITER);
        catalog.lockOpenVacancy(id);
        if (db.first("SELECT 1 FROM applications WHERE vacancy_id = ? AND status = 'started'",
                row -> true, id).isEmpty()) {
            throw new BusinessException(CONFLICT, "No candidate has started work");
        }
        db.update("UPDATE vacancies SET status = 'closed' WHERE id = ?", id);
        return catalog.vacancy(id);
    }

    List<Event> history(long id) throws SQLException {
        catalog.vacancy(vacancyId(id));
        return db.list("""
                SELECT changed_at, from_status, to_status, actor_role, reason
                FROM application_history WHERE application_id = ? ORDER BY id
                """, row -> new Event(row.getObject("changed_at", OffsetDateTime.class).toString(),
                row.getString("from_status"), row.getString("to_status"),
                row.getString("actor_role"), row.getString("reason")), id);
    }

    List<ChecklistItem> items(long id) throws SQLException {
        actor.requireRole(RECRUITER);
        var items = checklist.findItems(db.connection(), id);
        if (items.isEmpty()) {
            throw new BusinessException(NOT_FOUND, "Checklist not found");
        }
        return items.stream().map(item -> new ChecklistItem(id, item.name(), item.completed())).toList();
    }

    List<ChecklistItem> complete(long id, String name) throws SQLException {
        actor.requireRole(RECRUITER);
        if (!checklist.completeItem(db.connection(), id, Catalog.text(name, "item_name"))) {
            throw new BusinessException(NOT_FOUND, "Checklist item not found");
        }
        return items(id);
    }

    private long vacancyId(long id) throws SQLException {
        return db.first("SELECT vacancy_id FROM applications WHERE id = ?", row -> row.getLong(1), id)
                .orElseThrow(() -> new BusinessException(NOT_FOUND, "Application not found"));
    }

    private Application application(long id) throws SQLException {
        return db.first("SELECT * FROM applications WHERE id = ?", row -> new Application(id,
                row.getLong("vacancy_id"), row.getLong("candidate_id"), row.getString("status")), id)
                .orElseThrow(() -> new BusinessException(NOT_FOUND, "Application not found"));
    }

    private void recordEvent(long id, String from, String to, String reason) throws SQLException {
        db.update("""
                INSERT INTO application_history (application_id, from_status, to_status, actor_role, reason)
                VALUES (?, ?, ?, ?, ?)
                """, id, from, to, actor.role().name().toLowerCase(Locale.ROOT), reason);
    }
}
