package jp.tyokore.kenkoku.domain.country;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CountryInvitationTest {
    private final UUID invitee = UUID.randomUUID();
    private final UUID inviter = UUID.randomUUID();

    @Test void rejectsInvalidValues() {
        assertThrows(IllegalArgumentException.class, () -> new CountryInvitation(0, invitee, inviter, 1, 2));
        assertThrows(NullPointerException.class, () -> new CountryInvitation(1, null, inviter, 1, 2));
        assertThrows(NullPointerException.class, () -> new CountryInvitation(1, invitee, null, 1, 2));
        assertThrows(IllegalArgumentException.class, () -> new CountryInvitation(1, invitee, inviter, 2, 2));
    }

    @Test void expiresAtTheBoundary() {
        var invitation = new CountryInvitation(1, invitee, inviter, 100, 200);
        assertFalse(invitation.expired(199));
        assertTrue(invitation.expired(200));
        assertTrue(invitation.expired(201));
    }
}
