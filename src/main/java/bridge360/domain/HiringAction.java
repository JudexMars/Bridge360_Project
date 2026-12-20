package bridge360.domain;

import java.util.Locale;

import static bridge360.domain.Actor.Role.COMPANY;
import static bridge360.domain.Actor.Role.RECRUITER;
import static bridge360.domain.ApplicationStatus.*;
import static bridge360.domain.BusinessException.Kind.CONFLICT;

public enum HiringAction {
    ACCEPT(COMPANY, PROPOSED, ACCEPTED),
    REJECT(COMPANY, PROPOSED, REJECTED),
    CONFIRM_OFFER(COMPANY, ACCEPTED, OFFER_CONFIRMED),
    START_WORK(RECRUITER, OFFER_CONFIRMED, STARTED);

    private final Actor.Role role;
    private final ApplicationStatus from;
    private final ApplicationStatus to;

    HiringAction(Actor.Role role, ApplicationStatus from, ApplicationStatus to) {
        this.role = role;
        this.from = from;
        this.to = to;
    }

    public void checkRole(Actor actor) {
        actor.requireRole(role);
    }

    public record Change(ApplicationStatus status, String reason) {}

    public Change apply(ApplicationStatus current, String reason) {
        if (current != from) {
            throw new BusinessException(CONFLICT, "Cannot change status from " + current.name().toLowerCase(Locale.ROOT)
                    + " to " + to.name().toLowerCase(Locale.ROOT));
        }
        return new Change(to, this == REJECT ? Validation.requireText(reason, "reason") : null);
    }
}
