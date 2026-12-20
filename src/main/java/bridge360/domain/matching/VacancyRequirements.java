package bridge360.domain.matching;

import java.math.BigDecimal;

public record VacancyRequirements(String specialization, int minExperienceYears, BigDecimal salaryBudgetMax) {}
