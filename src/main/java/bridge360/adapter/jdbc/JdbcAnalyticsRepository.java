package bridge360.adapter.jdbc;

import bridge360.application.port.AnalyticsRepository;
import bridge360.application.view.ApplicationRow;
import bridge360.application.view.HiringSummary;
import bridge360.application.view.HiringSummary.ApplicationCounts;
import bridge360.application.view.HiringSummary.VacancyCounts;
import bridge360.application.view.VacancyApplicationCount;
import bridge360.domain.Actor;

import java.util.List;

record JdbcAnalyticsRepository(Jdbc db) implements AnalyticsRepository {
    private static final String VISIBLE = """
            FROM vacancies v LEFT JOIN applications a ON a.vacancy_id = v.id
            WHERE (? OR v.company_id = ?)
            """;

    @Override
    public HiringSummary summary(Actor actor) {
        return db.first("""
                SELECT COUNT(DISTINCT CASE WHEN v.status = 'open' THEN v.id END) AS open_count,
                       COUNT(DISTINCT CASE WHEN v.status = 'closed' THEN v.id END) AS closed_count,
                       COUNT(*) FILTER (WHERE a.status = 'proposed') AS proposed,
                       COUNT(*) FILTER (WHERE a.status = 'accepted') AS accepted,
                       COUNT(*) FILTER (WHERE a.status = 'rejected') AS rejected,
                       COUNT(*) FILTER (WHERE a.status = 'offer_confirmed') AS offer_confirmed,
                       COUNT(*) FILTER (WHERE a.status = 'started') AS started
                """ + VISIBLE, row -> new HiringSummary(
                new VacancyCounts(row.getLong("open_count"), row.getLong("closed_count")),
                new ApplicationCounts(row.getLong("proposed"), row.getLong("accepted"), row.getLong("rejected"),
                        row.getLong("offer_confirmed"), row.getLong("started"))),
                actor.role() == Actor.Role.RECRUITER, actor.companyId()).orElseThrow();
    }

    @Override
    public List<VacancyApplicationCount> countApplicationsByVacancy(Actor actor) {
        return db.list("SELECT v.id, COUNT(a.id) AS total " + VISIBLE + " GROUP BY v.id ORDER BY v.id",
                row -> new VacancyApplicationCount(row.getLong("id"), row.getLong("total")),
                actor.role() == Actor.Role.RECRUITER, actor.companyId());
    }

    @Override
    public List<ApplicationRow> listApplicationRows(long vacancyId) {
        return db.list("""
                SELECT id, candidate_id, status FROM applications WHERE vacancy_id = ? ORDER BY id
                """, row -> new ApplicationRow(row.getLong("id"), row.getLong("candidate_id"),
                JdbcApplicationRepository.readStatus(row.getString("status"))), vacancyId);
    }
}
