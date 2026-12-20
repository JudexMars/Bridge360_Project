package bridge360.domain;

import org.junit.jupiter.api.Test;

import static bridge360.domain.Actor.Role.COMPANY;
import static bridge360.domain.Actor.Role.RECRUITER;
import static org.junit.jupiter.api.Assertions.*;

class ActorTest {
    @Test
    void companyAlwaysHasAPositiveId() {
        assertThrows(IllegalArgumentException.class, () -> new Actor(COMPANY, null));
        assertThrows(IllegalArgumentException.class, () -> new Actor(COMPANY, 0L));
        assertThrows(IllegalArgumentException.class, () -> new Actor(COMPANY, -1L));
        assertEquals(1L, new Actor(COMPANY, 1L).companyId());
    }

    @Test
    void onlyRecruitersCanHaveNoCompany() {
        assertThrows(IllegalArgumentException.class, () -> new Actor(null, null));
        assertThrows(IllegalArgumentException.class, () -> new Actor(RECRUITER, 1L));
        assertNull(new Actor(RECRUITER, null).companyId());
    }
}
