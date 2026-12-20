package bridge360.hiring;

import bridge360.db.Jdbc;
import bridge360.http.Request;
import bridge360.http.Response;
import bridge360.http.Router;
import bridge360.domain.matching.RuleBasedCandidateMatcher;
import bridge360.relocation.JdbcChecklist;

import java.sql.Connection;

import static bridge360.domain.HiringAction.*;

public final class HiringApi {
    private static final JdbcChecklist CHECKLIST = new JdbcChecklist();

    private HiringApi() {}

    public static void register(Router router) {
        var matcher = new RuleBasedCandidateMatcher();
        router.add("POST", "/vacancies", (c, r) ->
                Response.created(catalog(c, r).createVacancy(r.body(Catalog.NewVacancy.class))));
        router.add("GET", "/vacancies", (c, r) -> Response.ok(catalog(c, r).vacancies()));
        router.add("GET", "/vacancies/{id}", (c, r) -> Response.ok(catalog(c, r).vacancy(r.id())));
        router.add("POST", "/candidates", (c, r) ->
                Response.created(catalog(c, r).createCandidate(r.body(Catalog.NewCandidate.class))));
        router.add("GET", "/candidates/{id}", (c, r) -> Response.ok(catalog(c, r).candidate(r.id())));
        router.add("GET", "/vacancies/{id}/matches", (c, r) ->
                Response.ok(catalog(c, r).matches(r.id(), matcher)));

        router.add("POST", "/vacancies/{id}/applications", (c, r) ->
                Response.created(applications(c, r).propose(r.id(), r.body(Applications.Proposal.class).candidateId())));
        router.add("GET", "/vacancies/{id}/applications", (c, r) ->
                Response.ok(applications(c, r).offers(r.id())));
        router.add("POST", "/vacancies/{id}/close", (c, r) -> {
            r.requireNoFields();
            return Response.ok(applications(c, r).close(r.id()));
        });
        router.add("POST", "/applications/{id}/accept", transition(ACCEPT));
        router.add("POST", "/applications/{id}/reject", (c, r) ->
                Response.ok(applications(c, r).transition(r.id(), REJECT, r.body(Applications.Rejection.class).reason())));
        router.add("POST", "/applications/{id}/confirm-offer", transition(CONFIRM_OFFER));
        router.add("POST", "/applications/{id}/start", transition(START_WORK));
        router.add("GET", "/applications/{id}/history", (c, r) ->
                Response.ok(applications(c, r).history(r.id())));
        router.add("GET", "/applications/{id}/checklist", (c, r) ->
                Response.ok(applications(c, r).items(r.id())));
        router.add("PATCH", "/applications/{id}/checklist", (c, r) ->
                Response.ok(applications(c, r).complete(r.id(), r.body(Applications.Completion.class).itemName())));

        router.add("GET", "/analytics", (c, r) -> Response.ok(new Analytics(catalog(c, r)).summary()));
        router.add("GET", "/analytics/vacancies", (c, r) -> Response.ok(new Analytics(catalog(c, r)).byVacancy()));
        router.add("GET", "/vacancies/{id}/applications.csv", (c, r) ->
                Response.csv(new Analytics(catalog(c, r)).csv(r.id())));
    }

    private static Router.Handler transition(bridge360.domain.HiringAction action) {
        return (connection, request) -> {
            request.requireNoFields();
            return Response.ok(applications(connection, request).transition(request.id(), action, null));
        };
    }

    private static Applications applications(Connection connection, Request request) {
        return new Applications(catalog(connection, request), CHECKLIST);
    }

    private static Catalog catalog(Connection connection, Request request) {
        return new Catalog(new Jdbc(connection), request.actor());
    }
}
