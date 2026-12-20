package bridge360.hiring;

import bridge360.domain.Actor;
import bridge360.domain.BusinessException;
import bridge360.db.Database;
import bridge360.db.Jdbc;
import bridge360.relocation.JdbcChecklist;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static bridge360.domain.Actor.Role.*;
import static bridge360.domain.HiringAction.*;
import static org.junit.jupiter.api.Assertions.*;

class ConcurrencyTest {
    @Test
    void concurrentConfirmationsCommitExactlyOneEventAndOneChecklist(@TempDir Path dir) throws Exception {
        try (var database = new Database("jdbc:h2:file:" + dir.resolve("race"))) {
            confirmConcurrently(database);
        }
    }

    private void confirmConcurrently(Database database) throws Exception {
        var checklist = new JdbcChecklist();
        var company = new Actor(COMPANY, 1L);
        var recruiter = new Actor(RECRUITER, null);
        long id = database.transaction(connection -> {
            var owner = new Catalog(new Jdbc(connection), company);
            var staff = new Catalog(new Jdbc(connection), recruiter);
            var vacancy = owner.createVacancy(new Catalog.NewVacancy("Developer", "Java", 0, BigDecimal.TEN));
            var candidate = staff.createCandidate(new Catalog.NewCandidate("Иван", "Java", 1, BigDecimal.ONE));
            var proposal = new Applications(staff, checklist).propose(vacancy.vacancyId(), candidate.candidateId());
            return new Applications(owner, checklist).transition(proposal.applicationId(), ACCEPT, null).applicationId();
        });

        var barrier = new CyclicBarrier(2);
        Callable<Boolean> confirm = () -> {
            try {
                database.transaction(c -> {
                    // Both workers must hold a connection before either starts the transition.
                    try {
                        barrier.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new SQLException(e);
                    } catch (BrokenBarrierException | TimeoutException e) {
                        throw new SQLException(e);
                    }
                    return new Applications(new Catalog(new Jdbc(c), company), checklist)
                            .transition(id, CONFIRM_OFFER, null);
                });
                return true;
            } catch (BusinessException e) {
                assertEquals(BusinessException.Kind.CONFLICT, e.kind());
                return false;
            }
        };
        var pool = Executors.newFixedThreadPool(2);
        try {
            var one = pool.submit(confirm);
            var two = pool.submit(confirm);
            assertNotEquals(one.get(10, TimeUnit.SECONDS), two.get(10, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
        database.transaction(connection -> {
            var service = new Applications(new Catalog(new Jdbc(connection), recruiter), checklist);
            assertEquals(3, service.history(id).size());
            assertEquals(4, service.items(id).size());
            return null;
        });
    }
}
