package bridge360.adapter.http;

import bridge360.application.CandidateService.NewCandidate;
import bridge360.application.VacancyService.NewVacancy;
import bridge360.application.port.AnalyticsRepository.ApplicationRow;
import bridge360.domain.Actor;
import bridge360.domain.HiringAction;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;
import java.util.Locale;

import static bridge360.domain.HiringAction.*;

public final class HiringController {
    private HiringController() {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private record CurrentUser(Actor.Role role, Long companyId) {}

    private record ProposeCandidateRequest(Long candidateId) {}
    private record RejectCandidateRequest(String reason) {}
    private record CompleteItemRequest(String itemName) {}

    public static void register(Router router) {
        router.add("GET", "/me", (services, request) ->
                Response.ok(new CurrentUser(request.actor().role(), request.actor().companyId())));
        router.add("POST", "/vacancies", (services, request) ->
                Response.created(services.vacancies().createVacancy(request.body(NewVacancy.class))));
        router.add("GET", "/vacancies", (services, request) ->
                Response.ok(services.vacancies().listVacancies()));
        router.add("GET", "/vacancies/{id}", (services, request) ->
                Response.ok(services.vacancies().getVacancy(request.id())));
        router.add("POST", "/candidates", (services, request) ->
                Response.created(services.candidates().createCandidate(request.body(NewCandidate.class))));
        router.add("GET", "/candidates/{id}", (services, request) ->
                Response.ok(services.candidates().getCandidate(request.id())));
        router.add("GET", "/vacancies/{id}/matches", (services, request) ->
                Response.ok(services.matching().findMatchingCandidates(request.id())));

        router.add("POST", "/vacancies/{id}/applications", (services, request) -> {
            var proposal = request.body(ProposeCandidateRequest.class);
            return Response.created(services.hiring().proposeCandidate(request.id(), proposal.candidateId()));
        });
        router.add("GET", "/vacancies/{id}/applications", (services, request) ->
                Response.ok(services.hiring().listApplications(request.id())));
        router.add("POST", "/vacancies/{id}/close", (services, request) -> {
            request.requireNoFields();
            return Response.ok(services.hiring().closeVacancy(request.id()));
        });
        router.add("POST", "/applications/{id}/accept", changeStatus(ACCEPT));
        router.add("POST", "/applications/{id}/reject", (services, request) -> {
            var rejection = request.body(RejectCandidateRequest.class);
            return Response.ok(services.hiring().changeStatus(request.id(), REJECT, rejection.reason()));
        });
        router.add("POST", "/applications/{id}/confirm-offer", changeStatus(CONFIRM_OFFER));
        router.add("POST", "/applications/{id}/start", changeStatus(START_WORK));
        router.add("GET", "/applications/{id}/history", (services, request) ->
                Response.ok(services.hiring().getStatusHistory(request.id())));
        router.add("GET", "/applications/{id}/checklist", (services, request) ->
                Response.ok(services.relocation().getChecklist(request.id())));
        router.add("PATCH", "/applications/{id}/checklist", (services, request) -> {
            var item = request.body(CompleteItemRequest.class);
            return Response.ok(services.relocation().completeChecklistItem(request.id(), item.itemName()));
        });

        router.add("GET", "/analytics", (services, request) ->
                Response.ok(services.analytics().summary()));
        router.add("GET", "/analytics/vacancies", (services, request) ->
                Response.ok(services.analytics().countApplicationsByVacancy()));
        router.add("GET", "/vacancies/{id}/applications.csv", (services, request) ->
                Response.csv(exportApplicationsCsv(services.analytics().exportApplications(request.id()))));
    }

    private static Router.Handler changeStatus(HiringAction action) {
        return (services, request) -> {
            request.requireNoFields();
            return Response.ok(services.hiring().changeStatus(request.id(), action, null));
        };
    }

    private static String exportApplicationsCsv(List<ApplicationRow> rows) {
        var csv = new StringBuilder("application_id,candidate_id,status\r\n");
        for (var row : rows) {
            csv.append(row.applicationId()).append(',').append(row.candidateId()).append(',')
                    .append(row.status().name().toLowerCase(Locale.ROOT)).append("\r\n");
        }
        return csv.toString();
    }
}
