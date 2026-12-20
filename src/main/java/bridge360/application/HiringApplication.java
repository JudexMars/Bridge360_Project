package bridge360.application;

import bridge360.application.port.Repositories;
import bridge360.application.port.Transactions;
import bridge360.domain.Actor;
import bridge360.domain.BusinessException;
import bridge360.domain.matching.CandidateMatcher;

import java.util.function.Function;

public final class HiringApplication {
    private final Transactions transactions;
    private final CandidateMatcher matcher;

    public HiringApplication(Transactions transactions, CandidateMatcher matcher) {
        this.transactions = transactions;
        this.matcher = matcher;
    }

    public boolean isReady() {
        return transactions.isReady();
    }

    public record Services(VacancyService vacancies, CandidateService candidates, MatchingService matching,
                           HiringService hiring, RelocationService relocation, AnalyticsService analytics) {}

    /** One actor and one transaction per call. Prepare the result before leaving the callback. */
    public <T> T execute(Actor actor, Function<Services, T> operation) {
        return transactions.execute(repositories -> {
            if (actor.role() == Actor.Role.COMPANY && !repositories.vacancies().companyExists(actor.companyId())) {
                throw new BusinessException(BusinessException.Kind.NOT_FOUND, "Company not found");
            }
            return operation.apply(servicesFor(actor, repositories));
        });
    }

    private Services servicesFor(Actor actor, Repositories repositories) {
        var vacancies = new VacancyService(actor, repositories.vacancies());
        var candidates = new CandidateService(actor, repositories.candidates());
        var relocation = new RelocationService(actor, repositories.relocation());
        return new Services(vacancies, candidates,
                new MatchingService(actor, vacancies, repositories.candidates(), matcher),
                new HiringService(actor, vacancies, candidates, repositories.applications(), relocation),
                relocation, new AnalyticsService(actor, vacancies, repositories.analytics()));
    }
}
