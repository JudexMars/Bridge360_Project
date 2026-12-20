package bridge360.adapter.jdbc;

import bridge360.application.CandidateService.NewCandidate;
import bridge360.application.HiringApplication;
import bridge360.application.VacancyService.NewVacancy;
import bridge360.domain.Actor;
import bridge360.domain.BusinessException;
import bridge360.domain.StatusChange;
import bridge360.domain.matching.RuleBasedCandidateMatcher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;

import static bridge360.domain.Actor.Role.COMPANY;
import static bridge360.domain.Actor.Role.RECRUITER;
import static bridge360.domain.ApplicationStatus.*;
import static bridge360.domain.HiringAction.*;
import static org.junit.jupiter.api.Assertions.*;

class ConcurrencyTest {
    private static final Actor OWNER = new Actor(COMPANY, 1L);
    private static final Actor STAFF = new Actor(RECRUITER, null);

    @Test
    void concurrentConfirmationsCommitExactlyOneEventAndOneChecklist(@TempDir Path dir) throws Exception {
        try (var database = new Database("jdbc:h2:file:" + dir.resolve("race"))) {
            var app = new HiringApplication(database, new RuleBasedCandidateMatcher());
            long id = prepareAcceptedApplication(app);
            var barrier = new CyclicBarrier(2);
            var confirm = attempt(app, OWNER, barrier, services ->
                    services.hiring().changeStatus(id, CONFIRM_OFFER, null));
            var outcomes = race(confirm, confirm);
            assertNotEquals(outcomes.get(0), outcomes.get(1));
            app.execute(STAFF, services -> {
                assertEquals(List.of(PROPOSED, ACCEPTED, OFFER_CONFIRMED),
                        services.hiring().getStatusHistory(id).stream().map(StatusChange::toStatus).toList());
                assertEquals(4, services.relocation().getChecklist(id).size());
                return null;
            });
        }
    }

    @Test
    void closeAndProposalProduceOnlyAConsistentOrdering(@TempDir Path dir) throws Exception {
        try (var database = new Database("jdbc:h2:file:" + dir.resolve("close"))) {
            var app = new HiringApplication(database, new RuleBasedCandidateMatcher());
            long id = prepareAcceptedApplication(app);
            app.execute(OWNER, services -> services.hiring().changeStatus(id, CONFIRM_OFFER, null));
            long vacancyId = app.execute(STAFF, services ->
                    services.hiring().changeStatus(id, START_WORK, null).vacancyId());
            long anna = createCandidate(app, "Анна");
            long oleg = createCandidate(app, "Олег");
            var barrier = new CyclicBarrier(2);
            var close = attempt(app, STAFF, barrier, services -> services.hiring().closeVacancy(vacancyId));
            var propose = attempt(app, STAFF, barrier, services -> services.hiring().proposeCandidate(vacancyId, anna));
            var results = race(close, propose);
            assertTrue(results.get(0));
            app.execute(STAFF, services -> {
                var applications = services.hiring().listApplications(vacancyId);
                assertEquals(results.get(1) ? 2 : 1, applications.size());
                if (results.get(1)) {
                    assertEquals(anna, applications.get(1).candidate().candidateId());
                    assertEquals(PROPOSED, applications.get(1).status());
                }
                return null;
            });
            var failure = assertThrows(BusinessException.class, () ->
                    app.execute(STAFF, services -> services.hiring().proposeCandidate(vacancyId, oleg)));
            assertEquals(BusinessException.Kind.CONFLICT, failure.kind());
        }
    }

    private static long prepareAcceptedApplication(HiringApplication app) {
        long vacancyId = app.execute(OWNER, services -> services.vacancies()
                .createVacancy(new NewVacancy("Developer", "Java", 0, BigDecimal.TEN)).vacancyId());
        long ivan = createCandidate(app, "Иван");
        long id = app.execute(STAFF, services -> services.hiring().proposeCandidate(vacancyId, ivan).applicationId());
        app.execute(OWNER, services -> services.hiring().changeStatus(id, ACCEPT, null));
        return id;
    }

    private static long createCandidate(HiringApplication app, String name) {
        return app.execute(STAFF, services -> services.candidates()
                .createCandidate(new NewCandidate(name, "Java", 1, BigDecimal.ONE)).candidateId());
    }

    private static Callable<Boolean> attempt(HiringApplication app, Actor actor, CyclicBarrier barrier,
                                             Function<HiringApplication.Services, ?> action) {
        return () -> {
            try {
                app.execute(actor, services -> {
                    // Both workers already hold a database session here.
                    try {
                        barrier.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new AssertionError(e);
                    } catch (BrokenBarrierException | TimeoutException e) {
                        throw new AssertionError(e);
                    }
                    return action.apply(services);
                });
                return true;
            } catch (BusinessException e) {
                assertEquals(BusinessException.Kind.CONFLICT, e.kind());
                return false;
            }
        };
    }

    private static List<Boolean> race(Callable<Boolean> first, Callable<Boolean> second) throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        try {
            var one = pool.submit(first);
            var two = pool.submit(second);
            return List.of(one.get(10, TimeUnit.SECONDS), two.get(10, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
    }
}
