package bridge360.application;

import bridge360.application.port.ApplicationRepository;
import bridge360.application.port.CandidateRepository;
import bridge360.application.port.RelocationRepository;
import bridge360.application.port.VacancyRepository;
import bridge360.application.view.ApplicationDetails;
import bridge360.domain.Actor;
import bridge360.domain.ApplicationStatus;
import bridge360.domain.BusinessException;
import bridge360.domain.Candidate;
import bridge360.domain.ChecklistItem;
import bridge360.domain.HiringAction;
import bridge360.domain.JobApplication;
import bridge360.domain.StatusChange;
import bridge360.domain.Vacancy;
import bridge360.domain.matching.CandidateProfile;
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
        @Override
        public Candidate create(String name, String specialization, int experienceYears, BigDecimal salaryExpectation) {
            throw new AssertionError("Unexpected call to create during confirmation");
        }

        @Override
        public Candidate find(long candidateId) {
            throw new AssertionError("Unexpected call to find during confirmation");
        }

        @Override
        public boolean wasProposedTo(long candidateId, long companyId) {
            throw new AssertionError("Unexpected call to wasProposedTo during confirmation");
        }

        @Override
        public List<CandidateProfile> listForMatching() {
            throw new AssertionError("Unexpected call to listForMatching during confirmation");
        }
    }

    private static final class MemoryApplications implements ApplicationRepository {
        private JobApplication current = new JobApplication(42, 7, 81, ACCEPTED);
        private final List<Event> events = new ArrayList<>(1);

        @Override
        public JobApplication find(long applicationId) {
            assertEquals(current.applicationId(), applicationId);
            return current;
        }

        @Override
        public long vacancyIdOf(long applicationId) {
            return find(applicationId).vacancyId();
        }

        @Override
        public void updateStatus(long applicationId, ApplicationStatus status) {
            current = find(applicationId).withStatus(status);
        }

        @Override
        public void addHistory(long applicationId, ApplicationStatus from, ApplicationStatus to,
                               Actor.Role role, String reason) {
            events.add(new Event(applicationId, from, to, role, reason));
        }

        @Override
        public long create(long vacancyId, long candidateId) {
            throw new AssertionError("Unexpected call to create during confirmation");
        }

        @Override
        public List<ApplicationDetails> listForVacancy(long vacancyId) {
            throw new AssertionError("Unexpected call to listForVacancy during confirmation");
        }

        @Override
        public boolean hasStartedCandidate(long vacancyId) {
            throw new AssertionError("Unexpected call to hasStartedCandidate during confirmation");
        }

        @Override
        public List<StatusChange> history(long applicationId) {
            throw new AssertionError("Unexpected call to history during confirmation");
        }
    }

    private static final class MemoryVacancies implements VacancyRepository {
        private long lockedId;

        @Override
        public Vacancy lockForUpdate(long vacancyId) {
            lockedId = vacancyId;
            return new Vacancy(vacancyId, 5, "Developer", "Java", 1, BigDecimal.TEN, Vacancy.Status.OPEN);
        }

        @Override
        public boolean companyExists(long companyId) {
            throw new AssertionError("Unexpected call to companyExists during confirmation");
        }

        @Override
        public List<Vacancy> listVisibleTo(Actor actor) {
            throw new AssertionError("Unexpected call to listVisibleTo during confirmation");
        }

        @Override
        public Vacancy find(long vacancyId) {
            throw new AssertionError("Unexpected call to find during confirmation");
        }

        @Override
        public void close(long vacancyId) {
            throw new AssertionError("Unexpected call to close during confirmation");
        }

        @Override
        public Vacancy create(long companyId, String title, String specialization,
                              int minExperienceYears, BigDecimal salaryBudgetMax) {
            throw new AssertionError("Unexpected call to create during confirmation");
        }
    }

    private static final class MemoryRelocation implements RelocationRepository {
        private final List<ChecklistItem> items = new ArrayList<>(4);

        @Override
        public void createChecklist(long applicationId, List<String> itemNames) {
            itemNames.forEach(name -> items.add(new ChecklistItem(applicationId, name, false)));
        }

        @Override
        public List<ChecklistItem> findItems(long applicationId) {
            throw new AssertionError("Unexpected call to findItems during confirmation");
        }

        @Override
        public boolean markCompleted(long applicationId, String itemName) {
            throw new AssertionError("Unexpected call to markCompleted during confirmation");
        }
    }
}
