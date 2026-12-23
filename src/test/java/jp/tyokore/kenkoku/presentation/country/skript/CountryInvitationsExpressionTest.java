package jp.tyokore.kenkoku.presentation.country.skript;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.application.country.CountryInvitationService;
import jp.tyokore.kenkoku.domain.country.CountryInvitation;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CountryInvitationsExpressionTest {
    private final CountryInvitationService invitations = mock(CountryInvitationService.class);
    private final UUID inviteeId = UUID.randomUUID();
    private final UUID inviterId = UUID.randomUUID();
    private final long expiresAt = Instant.parse("2026-01-02T03:04:00Z").toEpochMilli();

    @Test void listsPendingInvitationsWithNamesAndAReadableExpiry() throws Exception {
        OfflinePlayer invitee = mock(OfflinePlayer.class);
        OfflinePlayer inviter = mock(OfflinePlayer.class);
        when(invitee.getName()).thenReturn("招待された人");
        when(inviter.getName()).thenReturn("王様");
        when(invitations.pendingForCountry(7, 100))
                .thenReturn(List.of(new CountryInvitation(7, inviteeId, inviterId, 0, expiresAt)));

        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getOfflinePlayer(inviteeId)).thenReturn(invitee);
            bukkit.when(() -> Bukkit.getOfflinePlayer(inviterId)).thenReturn(inviter);

            assertArrayEquals(new String[] {inviteeId + "|招待された人|王様|2026-01-02 12:04"},
                    CountryInvitationsExpression.entries(invitations, 7, 100, ZoneId.of("Asia/Tokyo")));
        }
    }

    @Test void isEmptyWhenNothingIsPending() throws Exception {
        when(invitations.pendingForCountry(7, 100)).thenReturn(List.of());

        assertArrayEquals(new String[0], CountryInvitationsExpression.entries(invitations, 7, 100, ZoneId.of("Asia/Tokyo")));
    }
}
