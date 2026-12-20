package bridge360.hiring;

import bridge360.domain.Actor;

import java.sql.SQLException;
import java.util.List;

record Analytics(Catalog catalog) {
    record Vacancies(long open, long closed) {}
    record Counts(long proposed, long accepted, long rejected, long offerConfirmed, long started) {}
    record Summary(Vacancies vacancies, Counts applications) {}
    record Breakdown(long vacancyId, long applications) {}

    private static final String VISIBLE = """
            FROM vacancies v LEFT JOIN applications a ON a.vacancy_id = v.id
            WHERE (? OR v.company_id = ?)
            """;

    Summary summary() throws SQLException {
        Actor actor = catalog.actor();
        return catalog.db().first("""
                SELECT COUNT(DISTINCT CASE WHEN v.status = 'open' THEN v.id END) AS open_count,
                       COUNT(DISTINCT CASE WHEN v.status = 'closed' THEN v.id END) AS closed_count,
                       COUNT(*) FILTER (WHERE a.status = 'proposed') AS proposed,
                       COUNT(*) FILTER (WHERE a.status = 'accepted') AS accepted,
                       COUNT(*) FILTER (WHERE a.status = 'rejected') AS rejected,
                       COUNT(*) FILTER (WHERE a.status = 'offer_confirmed') AS offer_confirmed,
                       COUNT(*) FILTER (WHERE a.status = 'started') AS started
                """ + VISIBLE, row -> new Summary(
                new Vacancies(row.getLong("open_count"), row.getLong("closed_count")),
                new Counts(row.getLong("proposed"), row.getLong("accepted"), row.getLong("rejected"),
                        row.getLong("offer_confirmed"), row.getLong("started"))), actor.role() == Actor.Role.RECRUITER, actor.companyId()).orElseThrow();
    }

    List<Breakdown> byVacancy() throws SQLException {
        Actor actor = catalog.actor();
        return catalog.db().list("SELECT v.id, COUNT(a.id) AS total " + VISIBLE + " GROUP BY v.id ORDER BY v.id",
                row -> new Breakdown(row.getLong("id"), row.getLong("total")), actor.role() == Actor.Role.RECRUITER, actor.companyId());
    }

    String csv(long vacancyId) throws SQLException {
        catalog.vacancy(vacancyId);
        // Only numeric IDs and fixed status names are exported.
        var lines = catalog.db().list("""
                SELECT id, candidate_id, status FROM applications WHERE vacancy_id = ? ORDER BY id
                """, row -> row.getLong("id") + "," + row.getLong("candidate_id") + ","
                + row.getString("status") + "\r\n", vacancyId);
        return "application_id,candidate_id,status\r\n" + String.join("", lines);
    }
}
