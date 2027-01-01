package jp.tyokore.kenkoku.presentation.country.skript;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import jp.tyokore.kenkoku.application.country.CountryInvitationService;
import jp.tyokore.kenkoku.domain.country.CountryInvitation.AcceptResult;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AcceptInvitationEffectTest {
    private final CountryInvitationService invitations = mock(CountryInvitationService.class);
    private final CountryRepository countries = mock(CountryRepository.class);
    private final NationalityRepository nationalities = mock(NationalityRepository.class);
    private final UUID participantId = UUID.randomUUID();
    private final Player participant = mock(Player.class);

    @Test void notifiesTheParticipantOnceAndTheKingAndMembers() throws Exception {
        var kingId = UUID.randomUUID();
        var memberId = UUID.randomUUID();
        Player king = mock(Player.class);
        Player member = mock(Player.class);
        when(participant.getUniqueId()).thenReturn(participantId);
        when(participant.getName()).thenReturn("参加者");
        when(invitations.accept(participantId, 1, 100)).thenReturn(AcceptResult.ACCEPTED);
        when(countries.find(1)).thenReturn(Optional.of(new Country(1, "建国", List.of(participantId, kingId))));
        when(nationalities.members(1)).thenReturn(List.of(participantId, memberId));

        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(kingId)).thenReturn(king);
            bukkit.when(() -> Bukkit.getPlayer(memberId)).thenReturn(member);
            bukkit.when(() -> Bukkit.getPlayer(participantId)).thenReturn(participant);

            assertEquals("建国 に参加しました。", AcceptInvitationEffect.accept(
                    invitations, countries, nationalities, participant, 1, 100));
        }

        verify(king).sendMessage(Component.text("参加者 が 建国 に参加しました。"));
        verify(member).sendMessage(Component.text("参加者 が 建国 に参加しました。"));
        verify(participant, never()).sendMessage(Component.text("参加者 が 建国 に参加しました。"));
    }

    @Test void sendsNothingWhenTheInvitationIsRejected() throws Exception {
        when(participant.getUniqueId()).thenReturn(participantId);
        when(invitations.accept(participantId, 1, 100)).thenReturn(AcceptResult.NOT_FOUND);

        assertEquals("§c[エラー] §f招待が見つかりません。", AcceptInvitationEffect.accept(
                invitations, countries, nationalities, participant, 1, 100));

        verifyNoInteractions(countries, nationalities);
        verify(participant, never()).sendMessage(any(Component.class));
    }

    @Test void sendsNothingWhenAcceptingFails() throws Exception {
        when(participant.getUniqueId()).thenReturn(participantId);
        when(invitations.accept(participantId, 1, 100)).thenThrow(new SQLException("保存に失敗"));

        assertEquals("§c[エラー] §f参加に失敗しました。", AcceptInvitationEffect.accept(
                invitations, countries, nationalities, participant, 1, 100));

        verifyNoInteractions(countries, nationalities);
        verify(participant, never()).sendMessage(any(Component.class));
    }

    @Test void keepsTheJoinResultWhenNotifyingFails() throws Exception {
        when(participant.getUniqueId()).thenReturn(participantId);
        when(invitations.accept(participantId, 1, 100)).thenReturn(AcceptResult.ACCEPTED);
        when(countries.find(1)).thenThrow(new SQLException("読み込みに失敗"));

        assertEquals("国名不明の国 に参加しました。", AcceptInvitationEffect.accept(
                invitations, countries, nationalities, participant, 1, 100));

        verify(participant, never()).sendMessage(any(Component.class));
    }

    @Test void keepsTheCountryNameWhenTheMemberLookupFails() throws Exception {
        when(participant.getUniqueId()).thenReturn(participantId);
        when(invitations.accept(participantId, 1, 100)).thenReturn(AcceptResult.ACCEPTED);
        when(countries.find(1)).thenReturn(Optional.of(new Country(1, "建国", List.of())));
        when(nationalities.members(1)).thenThrow(new SQLException("読み込みに失敗"));

        assertEquals("建国 に参加しました。", AcceptInvitationEffect.accept(
                invitations, countries, nationalities, participant, 1, 100));
    }

    @Test void notifiesAKingWhoIsAlsoAMemberOnce() throws Exception {
        var kingId = UUID.randomUUID();
        Player king = mock(Player.class);
        when(participant.getUniqueId()).thenReturn(participantId);
        when(participant.getName()).thenReturn("参加者");
        when(invitations.accept(participantId, 1, 100)).thenReturn(AcceptResult.ACCEPTED);
        when(countries.find(1)).thenReturn(Optional.of(new Country(1, "建国", List.of(kingId))));
        when(nationalities.members(1)).thenReturn(List.of(kingId));

        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(kingId)).thenReturn(king);

            AcceptInvitationEffect.accept(invitations, countries, nationalities, participant, 1, 100);
        }

        verify(king, times(1)).sendMessage(any(Component.class));
    }
}
