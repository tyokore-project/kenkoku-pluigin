package jp.tyokore.kenkoku.presentation.country;

import static org.mockito.Mockito.*;
import java.util.*;
import jp.tyokore.kenkoku.application.country.CountryInvitationService;
import jp.tyokore.kenkoku.application.role.RoleService;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import jp.tyokore.kenkoku.presentation.npc.NpcDialog;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class CountryMenuTest {
    @Test void filtersCountriesAndRechecksAuthorityOnSelection() throws Exception {
        var player = mock(Player.class);
        var id = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(id);
        var countries = mock(CountryRepository.class);
        var members = mock(NationalityRepository.class);
        var dialogs = mock(NpcDialog.class);
        var menu = new CountryMenu(countries, members, mock(CountryInvitationService.class), mock(RoleService.class), dialogs);
        var hidden = new Country(3, "北", List.of(UUID.randomUUID()));
        var first = new Country(1, "東", List.of(id));
        var second = new Country(2, "西", List.of(id));
        when(countries.all()).thenReturn(List.of(hidden));
        menu.open(player);
        verifyNoInteractions(dialogs, members);
        when(countries.all()).thenReturn(List.of(first, hidden, second));
        menu.open(player);
        verify(members, never()).members(3);
        ArgumentCaptor<List<NpcDialog.Entry>> choices = ArgumentCaptor.captor();
        verify(dialogs).show(eq(player), eq(NpcDialog.Screen.COUNTRIES), anyString(), any(), isNull(), choices.capture(), eq(1));
        choices.getValue().getFirst().action().run();
        verifyNoMoreInteractions(dialogs);
        when(countries.find(1)).thenReturn(Optional.of(first));
        when(countries.all()).thenReturn(List.of(hidden, first));
        menu.open(player);
        verify(dialogs).show(eq(player), eq(NpcDialog.Screen.MANAGE), anyString(), any(), isNull(), anyList(), eq(1));
    }

    @Test void staleAnswerCannotDenyAReplacementInvitation() throws Exception {
        var player = mock(Player.class);
        var id = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(id);
        var countries = mock(CountryRepository.class);
        var country = new Country(1, "東", List.of(UUID.randomUUID()));
        when(countries.find(1)).thenReturn(Optional.of(country));
        var invites = mock(CountryInvitationService.class);
        var dialogs = mock(NpcDialog.class);
        var menu = new CountryMenu(countries, mock(NationalityRepository.class), invites, mock(RoleService.class), dialogs);
        var sender = country.kings().getFirst();
        var original = new jp.tyokore.kenkoku.domain.country.CountryInvitation(1, id, sender, 1, Long.MAX_VALUE);
        var replacement = new jp.tyokore.kenkoku.domain.country.CountryInvitation(1, id, sender, 2, Long.MAX_VALUE);
        when(invites.pending(eq(id), anyLong())).thenReturn(List.of(original), List.of(replacement));
        try (var bukkit = mockStatic(org.bukkit.Bukkit.class)) {
            bukkit.when(() -> org.bukkit.Bukkit.getOfflinePlayer(sender)).thenReturn(mock(org.bukkit.OfflinePlayer.class));
            var order = inOrder(dialogs);
            ArgumentCaptor<List<NpcDialog.Entry>> choices = ArgumentCaptor.captor();
            menu.inbox(player);
            order.verify(dialogs).show(eq(player), eq(NpcDialog.Screen.INBOX), anyString(), any(), isNull(), choices.capture(), eq(1));
            choices.getValue().getFirst().action().run();
            order.verify(dialogs).show(eq(player), eq(NpcDialog.Screen.ANSWER), anyString(), any(), isNull(), choices.capture(), eq(3));
            choices.getValue().get(1).action().run();
            verify(invites, never()).deny(any(), anyInt());
            order.verify(dialogs).show(eq(player), eq(NpcDialog.Screen.INBOX), anyString(), any(), isNull(), anyList(), eq(1));
        }
    }
}
