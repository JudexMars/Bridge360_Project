package bridge360.hiring;

import bridge360.db.Jdbc;
import bridge360.http.Request;
import bridge360.http.Response;
import bridge360.http.Router;
import bridge360.matching.RuleBasedCandidateMatcher;

import java.sql.Connection;

public final class HiringApi {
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
    }

    private static Catalog catalog(Connection connection, Request request) {
        return new Catalog(new Jdbc(connection), request.actor());
    }
}
