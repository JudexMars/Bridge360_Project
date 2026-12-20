package bridge360.domain.matching;

import java.math.BigDecimal;

public record CandidateProfile(long candidateId, String specialization, int experienceYears,
                               BigDecimal salaryExpectation) {}
