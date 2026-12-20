package bridge360.domain;

import java.math.BigDecimal;

import static bridge360.domain.BusinessException.Kind.INVALID;

public final class Validation {
    private Validation() {}

    public static String requireText(String value, String field) {
        String normalized = value == null ? "" : Text.stripEdges(value);
        if (normalized.isEmpty()) {
            throw new BusinessException(INVALID, field + " is required");
        }
        return normalized;
    }

    public static void validateYears(Integer years, String field) {
        if (years == null) {
            throw new BusinessException(INVALID, field + " is required");
        }
        if (years < 0) {
            throw new BusinessException(INVALID, field + " must be non-negative");
        }
    }

    public static void validateSalary(BigDecimal amount, String field) {
        if (amount == null) {
            throw new BusinessException(INVALID, field + " is required");
        }
        if (amount.signum() <= 0) {
            throw new BusinessException(INVALID, field + " must be positive");
        }
        // Keep plain decimal explanations bounded even for exponential JSON input.
        if (amount.precision() > 1000 || Math.abs((long) amount.scale()) > 1000) {
            throw new BusinessException(INVALID, field + " exceeds the supported decimal range");
        }
    }
}
