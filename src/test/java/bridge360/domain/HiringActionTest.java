package bridge360.domain;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static bridge360.domain.Actor.Role.*;
import static org.junit.jupiter.api.Assertions.*;

class HiringActionTest {
    @ParameterizedTest
    @CsvSource({
            "ACCEPT,        COMPANY,   PROPOSED,        ACCEPTED",
            "REJECT,        COMPANY,   PROPOSED,        REJECTED",
            "CONFIRM_OFFER, COMPANY,   ACCEPTED,        OFFER_CONFIRMED",
            "START_WORK,    RECRUITER, OFFER_CONFIRMED, STARTED"
    })
    void onlyTheExpectedRoleAndSourceStatusAreAllowed(HiringAction action, Actor.Role allowed,
                                                     ApplicationStatus from, ApplicationStatus to) {
        var recruiter = new Actor(RECRUITER, null);
        var company = new Actor(COMPANY, 1L);
        action.checkRole(allowed == COMPANY ? company : recruiter);
        var denied = assertThrows(BusinessException.class,
                () -> action.checkRole(allowed == COMPANY ? recruiter : company));
        assertEquals(BusinessException.Kind.FORBIDDEN, denied.kind());

        for (var status : ApplicationStatus.values()) {
            if (status == from) {
                var change = action.apply(status, "  Опыт  ");
                assertEquals(to, change.status());
                assertEquals(to == ApplicationStatus.REJECTED ? "Опыт" : null, change.reason());
            } else {
                var failure = assertThrows(BusinessException.class, () -> action.apply(status, "Опыт"));
                assertEquals(BusinessException.Kind.CONFLICT, failure.kind());
            }
        }
    }
}
