package bridge360.adapter.http;

import bridge360.domain.Actor;
import bridge360.domain.Actor.Role;
import com.sun.net.httpserver.Headers;

final class ActorResolver {
    private ActorResolver() {}

    static Actor resolve(Headers headers) {
        String role = required(headers, "X-Role");
        if (role.equals("recruiter")) {
            return new Actor(Role.RECRUITER, null);
        }
        if (!role.equals("company")) {
            throw new ApiException(400, "X-Role must be recruiter or company");
        }

        long id = Request.positiveId(required(headers, "X-Company-Id"), "X-Company-Id");
        return new Actor(Role.COMPANY, id);
    }

    private static String required(Headers headers, String name) {
        var values = headers.get(name);
        if (values == null || values.size() != 1 || values.get(0).isBlank()) {
            throw new ApiException(400, "Expected one " + name + " header");
        }
        return values.get(0);
    }
}
