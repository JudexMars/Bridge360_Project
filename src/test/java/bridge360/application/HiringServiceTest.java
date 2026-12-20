package bridge360.application;

import bridge360.application.port.ApplicationRepository;
import bridge360.application.port.CandidateRepository;
import bridge360.application.port.RelocationRepository;
import bridge360.application.port.VacancyRepository;
import bridge360.domain.*;
import bridge360.domain.matching.CandidateMatcher;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static bridge360.domain.ApplicationStatus.*;
import static org.junit.jupiter.api.Assertions.*;

class HiringServiceTest {
    @Test
    void confirmsOnlyTheSelectedApplicationWithoutAnyDatabase() {
        var owner = new Actor(Actor.Role.COMPANY, 5L);
        var vacancies = new MemoryVacancies();
        var applications = new MemoryApplications();
        var relocation = new MemoryRelocation();
        var candidates = new CandidateService(owner, new UnusedCandidates());
        var service = new HiringService(owner, new VacancyService(owner, vacancies), candidates,
                applications, new RelocationService(owner, relocation));

        var result = service.changeStatus(42, HiringAction.CONFIRM_OFFER, null);

        assertEquals(7, vacancies.lockedId);
        assertEquals(new JobApplication(42, 7, 81, OFFER_CONFIRMED), result);
        assertEquals(result, applications.find(42));
        assertEquals(List.of(new Event(42, ACCEPTED, OFFER_CONFIRMED, Actor.Role.COMPANY, null)),
                applications.events);
        assertEquals(List.of(new ChecklistItem(42, "разрешение на работу", false),
                new ChecklistItem(42, "виза", false), new ChecklistItem(42, "жильё", false),
                new ChecklistItem(42, "первичное обустройство", false)), relocation.items);
        var failure = assertThrows(BusinessException.class,
                () -> service.changeStatus(42, HiringAction.CONFIRM_OFFER, null));
        assertEquals(BusinessException.Kind.CONFLICT, failure.kind());
        assertEquals(1, applications.events.size());
        assertEquals(4, relocation.items.size());
    }

    private record Event(long id, ApplicationStatus from, ApplicationStatus to, Actor.Role role, String reason) {}

    private static final class UnusedCandidates implements CandidateRepository {
        public Candidate create(String name, String spec, int years, BigDecimal salary) {
            throw new UnsupportedOperationException();
        }
        public Candidate find(long id) { throw new UnsupportedOperationException(); }
        public boolean wasProposedTo(long id, long companyId) { throw new UnsupportedOperationException(); }
        public List<CandidateMatcher.Candidate> listForMatching() { throw new UnsupportedOperationException(); }
    }

    private static final class MemoryApplications implements ApplicationRepository {
        private JobApplication current = new JobApplication(42, 7, 81, ACCEPTED);
        private final List<Event> events = new ArrayList<>();

        public JobApplication find(long id) {
            assertEquals(current.applicationId(), id);
            return current;
        }

        public long vacancyIdOf(long id) {
            return find(id).vacancyId();
        }

        public void updateStatus(long id, ApplicationStatus status) {
            current = find(id).withStatus(status);
        }

        public void addHistory(long id, ApplicationStatus from, ApplicationStatus to, Actor.Role role, String reason) {
            events.add(new Event(id, from, to, role, reason));
        }

        public long create(long vacancyId, long candidateId) { throw new UnsupportedOperationException(); }
        public List<ApplicationDetails> listForVacancy(long id) { throw new UnsupportedOperationException(); }
        public boolean hasStartedCandidate(long id) { throw new UnsupportedOperationException(); }
        public List<StatusChange> history(long id) { throw new UnsupportedOperationException(); }
    }

    private static final class MemoryVacancies implements VacancyRepository {
        private long lockedId;

        public Vacancy lockForUpdate(long id) {
            lockedId = id;
            return new Vacancy(id, 5, "Developer", "Java", 1, BigDecimal.TEN, Vacancy.Status.OPEN);
        }

        public boolean companyExists(long id) { throw new UnsupportedOperationException(); }
        public List<Vacancy> listVisibleTo(Actor actor) { throw new UnsupportedOperationException(); }
        public Vacancy find(long id) { throw new UnsupportedOperationException(); }
        public void close(long id) { throw new UnsupportedOperationException(); }
        public Vacancy create(long id, String title, String spec, int years, BigDecimal salary) {
            throw new UnsupportedOperationException();
        }
    }

    private static final class MemoryRelocation implements RelocationRepository {
        private final List<ChecklistItem> items = new ArrayList<>();

        public void createChecklist(long applicationId, List<String> names) {
            names.forEach(name -> items.add(new ChecklistItem(applicationId, name, false)));
        }

        public List<ChecklistItem> findItems(long id) { throw new UnsupportedOperationException(); }
        public boolean markCompleted(long id, String name) { throw new UnsupportedOperationException(); }
    }
}
