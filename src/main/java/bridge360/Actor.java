package bridge360;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record Actor(Role role, Long companyId) {
    public Actor {
        if (role == null) {
            throw new IllegalArgumentException("Role is required");
        }
        if (role == Role.COMPANY && (companyId == null || companyId <= 0)) {
            throw new IllegalArgumentException("Company ID must be positive");
        }
        if (role == Role.RECRUITER && companyId != null) {
            throw new IllegalArgumentException("Recruiter cannot have a company ID");
        }
    }

    public enum Role {
        @JsonProperty("recruiter") RECRUITER,
        @JsonProperty("company") COMPANY
    }

    public void requireRole(Role expected) {
        if (role != expected) {
            throw new BusinessException(BusinessException.Kind.FORBIDDEN, "Operation not permitted for this role");
        }
    }

    /** For resources visible to all recruiters and to their owning company. */
    public void requireCompanyAccess(long ownerId) {
        if (role == Role.COMPANY && companyId != ownerId) {
            throw new BusinessException(BusinessException.Kind.FORBIDDEN, "Resource belongs to another company");
        }
    }
}
