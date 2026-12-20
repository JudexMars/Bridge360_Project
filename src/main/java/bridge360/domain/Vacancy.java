package bridge360.domain;

import java.math.BigDecimal;

public record Vacancy(long vacancyId, long companyId, String title, String specialization,
                      int minExperienceYears, BigDecimal salaryBudgetMax, Status status) {
    public enum Status { OPEN, CLOSED }

    public void requireOpen() {
        if (status != Status.OPEN) {
            throw new BusinessException(BusinessException.Kind.CONFLICT, "Vacancy is closed");
        }
    }
}
