package bridge360.http;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.sun.net.httpserver.Headers;

import java.sql.Connection;
import java.sql.SQLException;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record Actor(Role role, Long companyId) {
    public enum Role {
        @JsonProperty("recruiter") RECRUITER,
        @JsonProperty("company") COMPANY
    }

    static Actor resolve(Headers headers, Connection connection) throws SQLException {
        String role = required(headers, "X-Role");
        if (role.equals("recruiter")) {
            return new Actor(Role.RECRUITER, null);
        }
        if (!role.equals("company")) {
            throw new ApiException(400, "X-Role must be recruiter or company");
        }

        long id = Request.positiveId(required(headers, "X-Company-Id"), "X-Company-Id");
        try (var sql = connection.prepareStatement("SELECT 1 FROM companies WHERE id = ?")) {
            sql.setLong(1, id);
            try (var rows = sql.executeQuery()) {
                if (!rows.next()) {
                    throw new ApiException(404, "Company not found");
                }
            }
        }
        return new Actor(Role.COMPANY, id);
    }

    private static String required(Headers headers, String name) {
        var values = headers.get(name);
        if (values == null || values.size() != 1 || values.get(0).isBlank()) {
            throw new ApiException(400, "Expected one " + name + " header");
        }
        return values.get(0);
    }

    public void requireRole(Role expected) {
        if (role != expected) {
            throw new ApiException(403, "Operation not permitted for this role");
        }
    }

    /** For resources visible to all recruiters and to their owning company. */
    public void requireCompanyAccess(long ownerId) {
        if (role == Role.COMPANY && companyId != ownerId) {
            throw new ApiException(403, "Resource belongs to another company");
        }
    }
}
