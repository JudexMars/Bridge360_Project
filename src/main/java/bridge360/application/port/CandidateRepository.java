package bridge360.application.port;

import bridge360.domain.Candidate;
import bridge360.domain.matching.CandidateMatcher;

import java.math.BigDecimal;
import java.util.List;

public interface CandidateRepository {
    Candidate create(String name, String specialization, int experienceYears, BigDecimal salaryExpectation);

    Candidate find(long candidateId);

    boolean wasProposedTo(long candidateId, long companyId);

    List<CandidateMatcher.Candidate> listForMatching();
}
